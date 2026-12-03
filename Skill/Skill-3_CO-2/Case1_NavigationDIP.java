import java.util.*;

record Coordinates(double latitude, double longitude) {}

record Route(String from, String to, double distance) {}

interface GpsPort {
    Coordinates currentLocation();
}

interface RouteStore {
    void save(Route route);
}

class FakeGps implements GpsPort {

    public Coordinates currentLocation() {
        return new Coordinates(17.4, 78.4);
    }
}

class MemoryRouteStore implements RouteStore {

    List<Route> routes = new ArrayList<>();

    public void save(Route route) {
        routes.add(route);
    }
}

class NavigationService {

    private GpsPort gps;
    private RouteStore store;

    NavigationService(GpsPort gps, RouteStore store) {
        this.gps = gps;
        this.store = store;
    }

    Route plan(String destination) {

        Coordinates c = gps.currentLocation();

        Route route = new Route(
            c.latitude() + "," + c.longitude(),
            destination,
            12.5
        );

        store.save(route);

        return route;
    }
}

public class Case1_NavigationDIP {

    public static void main(String[] args) {

        GpsPort gps = new FakeGps();
        RouteStore store = new MemoryRouteStore();

        NavigationService navigation =
            new NavigationService(gps, store);

        Route route = navigation.plan("Warehouse");

        System.out.println("Route: " + route);
        System.out.println("Navigation Successful");
    }
}
