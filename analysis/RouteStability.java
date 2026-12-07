/*
 * Route stability: how often a re-plan changes the route the plugin showed a moment before (D-023).
 *
 * Plays the planner's own advice with uniform random requests and, after every search and hand-in,
 * compares the new plan with what the previous one showed. Running, Agility 62+, measured action
 * times. With "wander", each visit finds the customer on a random walkable tile within 3 of its spawn
 * point and the player stops next to it; otherwise the customer stands on the spawn point.
 *
 * From the plugin repository, after ./gradlew compileJava processResources:
 *   javac -cp build/classes/java/main -d build/route-stability docs/analysis/RouteStability.java
 *   java -cp build/classes/java/main:build/resources/main:build/route-stability RouteStability 24 1000 [wander]
 */

import com.fastarceuuslibrary.core.Customer;
import com.fastarceuuslibrary.core.Layout;
import com.fastarceuuslibrary.core.LibraryData;
import com.fastarceuuslibrary.core.Timing;
import com.fastarceuuslibrary.core.nav.CollisionGrid;
import com.fastarceuuslibrary.core.nav.DistanceField;
import com.fastarceuuslibrary.core.nav.LibraryGraph;
import com.fastarceuuslibrary.core.nav.MovementSettings;
import com.fastarceuuslibrary.core.plan.Plan;
import com.fastarceuuslibrary.core.plan.Planner;
import com.fastarceuuslibrary.core.plan.PlayerState;
import com.fastarceuuslibrary.core.solver.PolicySolver;
import com.fastarceuuslibrary.core.solver.RouteCosts;
import com.fastarceuuslibrary.core.solver.Solution;
import com.fastarceuuslibrary.core.solver.TripTable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class RouteStability
{
	private static LibraryGraph g;
	private static CollisionGrid grid;
	private static Random rnd;

	public static void main(String[] a)
	{
		int layouts = Integer.parseInt(a[0]);
		int perLayout = Integer.parseInt(a[1]);
		boolean wander = a.length > 2 && a[2].equals("wander");
		g = LibraryGraph.create(new MovementSettings(true, Timing.STAIRS, Timing.RAILING, 62));
		grid = CollisionGrid.loadLibrary();

		long books = 0;
		long searches = 0, searchChanged = 0, heldMidTrip = 0, heldMidTripChanged = 0;
		double dropCost = 0;
		long heldAsks = 0, heldAsksLeave = 0, leaveChanged = 0, deliverChanged = 0;
		long fetchHandIns = 0, followUpChanged = 0, fromArrivalChanged = 0;
		double stickCost = 0;
		double gainSum = 0;

		for (int i = 0; i < layouts; i++)
		{
			int id = (int) ((long) i * LibraryData.LAYOUT_COUNT / layouts);
			Layout layout = Layout.byId(id);
			RouteCosts rc = RouteCosts.build(g, layout, Timing.SEARCH);
			Solution sol = new PolicySolver(new TripTable(rc), 1e-3, () -> false).solve();
			gainSum += sol.getGain();
			Planner planner = new Planner(g, layout, rc, sol);
			rnd = new Random(id);

			int node = g.customerTiles(0)[0];
			int inv = 0;
			int reqC = -1;
			int reqB = -1;
			int last = 0;
			int delivered = 0;
			Plan plan = planner.plan(new PlayerState(node, inv, -1, -1, last, 0));
			while (delivered < perLayout)
			{
				Plan.Stop stop = plan.getStops().get(0);
				int from = node;
				node = arrive(node, stop, wander);
				Plan next;
				if (stop.getType() == Plan.StopType.SEARCH)
				{
					inv |= 1 << stop.getBook().ordinal();
					next = planner.plan(new PlayerState(node, inv, reqC, reqB, last, 0));
					List<Plan.Stop> rest = plan.getStops().subList(1, plan.getStops().size());
					boolean changed = !keys(rest).equals(keys(next.getStops()));
					searches++;
					searchChanged += changed ? 1 : 0;
					if (stop.getBook().ordinal() == reqB && rest.size() > 1)
					{
						heldMidTrip++;
						heldMidTripChanged += changed ? 1 : 0;
						dropCost += dropCost(rc, sol, rest, node, inv, reqC, reqB);
					}
				}
				else if (stop.getType() == Plan.StopType.ASK)
				{
					reqC = stop.getCustomer().ordinal();
					reqB = rnd.nextInt(RouteCosts.BOOKS);
					next = planner.plan(new PlayerState(node, inv, reqC, reqB, last, 0));
					if ((inv & (1 << reqB)) != 0)
					{
						// The game hands a held book over in this conversation, whatever the plan shows.
						heldAsks++;
						boolean leaves = next.getStops().size() > 1;
						String shown = key(leaves ? next.getStops().get(0) : next.getFollowUp().get(0));
						inv &= ~(1 << reqB);
						last = reqC;
						reqC = -1;
						reqB = -1;
						delivered++;
						next = planner.plan(new PlayerState(node, inv, -1, -1, last, 0));
						boolean changed = !shown.equals(key(next.getStops().get(0)));
						if (leaves)
						{
							heldAsksLeave++;
							leaveChanged += changed ? 1 : 0;
						}
						else
						{
							deliverChanged += changed ? 1 : 0;
						}
					}
				}
				else
				{
					inv &= ~(1 << reqB);
					last = reqC;
					reqC = -1;
					reqB = -1;
					delivered++;
					next = planner.plan(new PlayerState(node, inv, -1, -1, last, 0));
					fetchHandIns++;
					if (!key(plan.getFollowUp().get(0)).equals(key(next.getStops().get(0))))
					{
						followUpChanged++;
						stickCost += walk(rc, plan.getFollowUp(), node) + sol.value(askOf(plan.getFollowUp()), inv | searched(plan.getFollowUp()))
							- walk(rc, next.getStops(), node) - sol.value(askOf(next.getStops()), inv | searched(next.getStops()));
					}
					Plan fromArrival = planner.plan(new PlayerState(arrive(from, stop, false), inv, -1, -1, last, 0));
					fromArrivalChanged += key(fromArrival.getStops().get(0)).equals(key(next.getStops().get(0))) ? 0 : 1;
				}
				plan = next;
			}
			books += delivered;
		}

		double perBook = gainSum / layouts + 2 * Timing.DIALOGUE_PER_BOOK;
		System.out.printf("%d layouts, %d books, customers %s%n", layouts, books, wander ? "wandering up to 3 tiles" : "on their spawn point");
		System.out.printf("Searches: %d; the rest of the route changed after %d (%.1f%%).%n",
			searches, searchChanged, pct(searchChanged, searches));
		System.out.printf("  Requested book picked up with more searches planned after it: %d (%.1f per 100 books); changed after %d.%n",
			heldMidTrip, 100.0 * heldMidTrip / books, heldMidTripChanged);
		System.out.printf("  Walking straight to the customer there instead costs %.2f half-ticks per book (%.2f%% of %.1f ticks).%n",
			dropCost / books, 100 * dropCost / books / perBook, perBook / 2);
		System.out.printf("Requests for a held book: %d. The plan leaves the customer first in %d; the next step shown changed at the"
				+ " hand-in in %d of those, and in %d of the other %d (%.1f%%).%n",
			heldAsks, heldAsksLeave, leaveChanged, deliverChanged, heldAsks - heldAsksLeave, pct(deliverChanged, heldAsks - heldAsksLeave));
		System.out.printf("Hand-ins after a trip: %d. The next step shown changed in %d (%.1f%%); keeping it would cost %.2f half-ticks"
				+ " per book (%.2f%%).%n",
			fetchHandIns, followUpChanged, pct(followUpChanged, fetchHandIns), stickCost / books, 100 * stickCost / books / perBook);
		System.out.printf("  Next step planned from where the walk ends with the customer on its spawn point: changed in %d (%.1f%%).%n",
			fromArrivalChanged, pct(fromArrivalChanged, fetchHandIns));
	}

	/** Model time lost by walking straight to the customer instead of finishing the trip. */
	private static double dropCost(RouteCosts rc, Solution sol, List<Plan.Stop> rest, int node, int inv, int c, int r)
	{
		double direct = g.fieldToCustomer(c).distance(node) + sol.restockValue(c, inv & ~(1 << r));
		double keep = walk(rc, rest, node) + sol.restockValue(c, (inv | searched(rest)) & ~(1 << r));
		return direct - keep;
	}

	/** Travel and search time of these stops, in order, from {@code node}. */
	private static int walk(RouteCosts rc, List<Plan.Stop> stops, int node)
	{
		int t = 0;
		int[] at = null;
		for (Plan.Stop s : stops)
		{
			DistanceField f = field(s);
			t += at == null ? f.distance(node) : f.distanceFrom(at);
			t += s.getType() == Plan.StopType.SEARCH ? rc.getSearchCost() : 0;
			at = s.getTargetNodes();
		}
		return t;
	}

	private static int searched(List<Plan.Stop> stops)
	{
		int mask = 0;
		for (Plan.Stop s : stops)
		{
			mask |= s.getType() == Plan.StopType.SEARCH ? 1 << s.getBook().ordinal() : 0;
		}
		return mask;
	}

	private static int askOf(List<Plan.Stop> stops)
	{
		return stops.get(stops.size() - 1).getCustomer().ordinal();
	}

	private static DistanceField field(Plan.Stop s)
	{
		return s.isBookcase() ? g.fieldToSlot(s.getSlot()) : g.fieldToCustomer(s.getCustomer().ordinal());
	}

	/** Where the player stops: the end of the walk to the stop. */
	private static int arrive(int node, Plan.Stop stop, boolean wander)
	{
		DistanceField f = !stop.isBookcase() && wander ? g.getNav().distancesTo(wanderTiles(stop.getCustomer())) : field(stop);
		int cur = node;
		for (int nx = f.next(cur); nx >= 0; nx = f.next(cur))
		{
			cur = nx;
		}
		return cur;
	}

	/** Tiles next to the customer after a random wander within 3 tiles of its spawn point. */
	private static int[] wanderTiles(Customer c)
	{
		while (true)
		{
			int x = c.getSpawnX() + rnd.nextInt(7) - 3;
			int y = c.getSpawnY() + rnd.nextInt(7) - 3;
			if (!grid.isWalkable(x, y, 0))
			{
				continue;
			}
			List<Integer> t = new ArrayList<>();
			int[][] off = {{0, 1}, {0, -1}, {1, 0}, {-1, 0}};
			for (int[] o : off)
			{
				if (grid.isWalkable(x + o[0], y + o[1], 0))
				{
					t.add(g.getNav().node(x + o[0], y + o[1], 0));
				}
			}
			if (!t.isEmpty())
			{
				return t.stream().mapToInt(Integer::intValue).toArray();
			}
		}
	}

	private static String key(Plan.Stop s)
	{
		return s.getType() + ":" + (s.getBook() == null ? "" : s.getBook().name()) + ":" + (s.getCustomer() == null ? "" : s.getCustomer().name());
	}

	private static List<String> keys(List<Plan.Stop> stops)
	{
		List<String> out = new ArrayList<>();
		for (Plan.Stop s : stops)
		{
			out.add(key(s));
		}
		return out;
	}

	private static double pct(long a, long b)
	{
		return b == 0 ? 0 : 100.0 * a / b;
	}
}
