import java.util.*;
import java.util.function.*;

enum ElevatorState {
    IDLE,
    MOVING_UP,
    MOVING_DOWN,
    DOOR_OPEN,
    EMERGENCY,
    MAINTENANCE
}

enum Event {
    REQUEST_UP,
    REQUEST_DOWN,
    ARRIVE,
    OPEN_DOOR,
    CLOSE_DOOR,
    EMERGENCY_STOP,
    RESET,
    SERVICE
}

class Elevator {

    private ElevatorState state = ElevatorState.IDLE;

    ElevatorState getState() {
        return state;
    }

    void handle(Event event) {

        state = switch (state) {

            case IDLE -> switch (event) {
                case REQUEST_UP -> ElevatorState.MOVING_UP;
                case REQUEST_DOWN -> ElevatorState.MOVING_DOWN;
                case OPEN_DOOR -> ElevatorState.DOOR_OPEN;
                case EMERGENCY_STOP -> ElevatorState.EMERGENCY;
                case SERVICE -> ElevatorState.MAINTENANCE;
                default -> state;
            };

            case MOVING_UP, MOVING_DOWN ->
                event == Event.ARRIVE ? ElevatorState.IDLE :
                event == Event.EMERGENCY_STOP ? ElevatorState.EMERGENCY :
                state;

            case DOOR_OPEN ->
                event == Event.CLOSE_DOOR ? ElevatorState.IDLE :
                event == Event.EMERGENCY_STOP ? ElevatorState.EMERGENCY :
                state;

            case EMERGENCY ->
                event == Event.RESET ? ElevatorState.IDLE : state;

            case MAINTENANCE ->
                event == Event.RESET ? ElevatorState.IDLE : state;
        };
    }
}

interface ElevatorListener {
    void onEvent(String message);
}

class ElevatorEvents {

    private List<ElevatorListener> listeners = new ArrayList<>();

    void subscribe(ElevatorListener listener) {
        listeners.add(listener);
    }

    void publish(String message) {
        for (ElevatorListener listener : listeners)
            listener.onEvent(message);
    }
}

public class Case4_ElevatorState {

    public static void main(String[] args) {

        System.out.println(
            "Four Boolean Flags Combinations: " +
            (int) Math.pow(2, 4)
        );

        Elevator elevator = new Elevator();

        elevator.handle(Event.REQUEST_UP);

        System.out.println("State: " + elevator.getState());

        elevator.handle(Event.ARRIVE);

        System.out.println("State: " + elevator.getState());

        // Observer Pattern

        ElevatorEvents events = new ElevatorEvents();

        events.subscribe(
            message -> System.out.println("Display: " + message)
        );

        events.subscribe(
            message -> System.out.println("Logger: " + message)
        );

        events.publish("Floor 3 Requested");

        // Functional Interfaces

        Predicate<Integer> validFloor =
            floor -> floor >= 0 && floor <= 20;

        Function<Integer, String> describe =
            floor -> "Floor " + floor;

        Consumer<String> display =
            System.out::println;

        Supplier<String> status =
            () -> "Elevator Ready";

        if (validFloor.test(3)) {
            display.accept(describe.apply(3));
        }

        System.out.println(status.get());
    }
}
