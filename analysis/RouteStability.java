/*
 * Route stability: how often a re-plan changes the route the plugin showed a moment before (D-023, D-024).
 *
 * Plays the planner's own advice with uniform random requests, walking every leg the way the game
 * walks it, and after every search and hand-in compares the new plan with what was shown before.
 * Running, Agility 62+, measured action times. Customers:
 *   spawn   stand on their spawn point;
 *   unseen  stand on a random walkable tile within 3 of it, redrawn at every conversation, and the
 *           planner assumes the spawn point (a customer who moves after the route was planned);
 *   seen    the same, but the planner sees where they stand (one who stays put meanwhile).
 *
 * From the plugin repository, after ./gradlew compileJava processResources:
 *   javac -cp build/classes/java/main -d build/route-stability docs/analysis/RouteStability.java
 *   java -cp build/classes/java/main:build/resources/main:build/route-stability RouteStability 24 1000 spawn
 */

import com.fastarceuuslibrary.core.Customer;
import com.fastarceuuslibrary.core.Layout;
import com.fastarceuuslibrary.core.LibraryData;
import com.fastarceuuslibrary.core.Timing;
import com.fastarceuuslibrary.core.nav.CollisionGrid;
import com.fastarceuuslibrary.core.nav.LibraryGraph;
import com.fastarceuuslibrary.core.nav.MovementSettings;
import com.fastarceuuslibrary.core.plan.Plan;
import com.fastarceuuslibrary.core.plan.Planner;
import com.fastarceuuslibrary.core.plan.PlayerState;
import com.fastarceuuslibrary.core.solver.PolicySolver;
import com.fastarceuuslibrary.core.solver.RouteCosts;
import com.fastarceuuslibrary.core.solver.Solution;
import com.fastarceuuslibrary.core.solver.TripTable;
import java.util.Collections;
import java.util.Random;

public class RouteStability
{
	private static LibraryGraph g;
	private static Random rnd;

	public static void main(String[] a)
	{
		int layouts = Integer.parseInt(a[0]);
		int perLayout = Integer.parseInt(a[1]);
		String mode = a[2];
		boolean wander = !mode.equals("spawn");
		boolean seen = mode.equals("seen");
		g = LibraryGraph.create(new MovementSettings(true, Timing.STAIRS, Timing.RAILING, 62));
		CollisionGrid grid = CollisionGrid.loadLibrary();

		long books = 0, searches = 0, stopsChanged = 0, followChanged = 0;
		long heldAsks = 0, heldChanged = 0, tripHandIns = 0, tripChanged = 0;
		for (int i = 0; i < layouts; i++)
		{
			int id = (int) ((long) i * LibraryData.LAYOUT_COUNT / layouts);
			Layout layout = Layout.byId(id);
			RouteCosts rc = RouteCosts.build(g, layout, Timing.SEARCH);
			Solution sol = new PolicySolver(new TripTable(rc), 1e-3, () -> false).solve();
			Planner planner = new Planner(g, layout, rc, sol);
			rnd = new Random(id);

			int[] at = wander ? new int[Customer.COUNT] : null;
			move(at, grid);
			int node = g.customerTiles(0)[0];
			int inv = 0, reqC = -1, reqB = -1, last = 0, delivered = 0;
			Plan plan = planner.plan(new PlayerState(node, inv, -1, -1, last, 0, seen ? at : null, false));
			while (delivered < perLayout)
			{
				Plan.Stop stop = plan.getStops().get(0);
				int[] path = Planner.walk(g, node, Collections.singletonList(stop), at).get(0);
				node = path[path.length - 1];
				if (stop.getType() == Plan.StopType.SEARCH)
				{
					inv |= 1 << stop.getBook().ordinal();
					Plan next = planner.plan(new PlayerState(node, inv, reqC, reqB, last, 0, seen ? at : null, false));
					searches++;
					stopsChanged += plan.getStops().subList(1, plan.getStops().size()).equals(next.getStops()) ? 0 : 1;
					followChanged += plan.getFollowUp().equals(next.getFollowUp()) ? 0 : 1;
					plan = next;
					continue;
				}
				// A conversation: customers move meanwhile; what you do next is planned from where you stand.
				move(at, grid);
				boolean held = false;
				if (stop.getType() == Plan.StopType.ASK)
				{
					reqC = stop.getCustomer().ordinal();
					reqB = rnd.nextInt(RouteCosts.BOOKS);
					held = (inv & (1 << reqB)) != 0;
					plan = planner.plan(new PlayerState(node, inv, reqC, reqB, last, 0, seen ? at : null, held));
					if (!held)
					{
						continue;
					}
				}
				String shown = key(plan.getFollowUp().get(0));
				inv &= ~(1 << reqB);
				last = reqC;
				reqC = -1;
				reqB = -1;
				delivered++;
				plan = planner.plan(new PlayerState(node, inv, -1, -1, last, 0, seen ? at : null, false));
				boolean changed = !shown.equals(key(plan.getStops().get(0)));
				heldAsks += held ? 1 : 0;
				heldChanged += held && changed ? 1 : 0;
				tripHandIns += held ? 0 : 1;
				tripChanged += !held && changed ? 1 : 0;
			}
			books += delivered;
		}

		System.out.printf("%d layouts, %d books, customers: %s%n", layouts, books, mode);
		System.out.printf("Searches: %d; the rest of the route changed after %d, the follow-up after %d.%n",
			searches, stopsChanged, followChanged);
		System.out.printf("Requests for a held book: %d; the next step shown changed at the hand-in in %d (%.1f%%).%n",
			heldAsks, heldChanged, pct(heldChanged, heldAsks));
		System.out.printf("Hand-ins after a trip: %d; the next step shown changed in %d (%.1f%%).%n",
			tripHandIns, tripChanged, pct(tripChanged, tripHandIns));
		System.out.printf("All hand-ins: the next step shown changed in %.1f%%.%n", pct(heldChanged + tripChanged, books));
	}

	/** Puts each customer on a random walkable tile within 3 of their spawn point. */
	private static void move(int[] at, CollisionGrid grid)
	{
		for (int c = 0; at != null && c < at.length; c++)
		{
			Customer customer = Customer.byIndex(c);
			int x;
			int y;
			do
			{
				x = customer.getSpawnX() + rnd.nextInt(7) - 3;
				y = customer.getSpawnY() + rnd.nextInt(7) - 3;
			}
			while (!grid.isWalkable(x, y, 0) || g.tilesAround(g.getNav().node(x, y, 0)).length == 0);
			at[c] = g.getNav().node(x, y, 0);
		}
	}

	private static String key(Plan.Stop s)
	{
		return s.getType() + ":" + (s.getBook() == null ? "" : s.getBook().name()) + ":" + (s.getCustomer() == null ? "" : s.getCustomer().name());
	}

	private static double pct(long a, long b)
	{
		return b == 0 ? 0 : 100.0 * a / b;
	}
}
