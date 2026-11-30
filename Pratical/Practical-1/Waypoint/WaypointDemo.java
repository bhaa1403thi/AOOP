import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

// ============================================================
// WAYPOINT SMART PARKING MANAGEMENT SYSTEM
// Java 17+ (uses records)
// Save as: WaypointDemo.java
//
// Includes:
// 1. Typed identifiers and immutable Money value object
// 2. Encapsulated Customer, Vehicle, ParkingSpot and Booking
// 3. Design-by-Contract SpotAllocator interface
// 4. Three valid allocation strategies
// 5. Reusable contract tests and an intentionally defective saboteur
// 6. Customer-owned vehicle registration
// 7. Booking/payment validation and cancellation
// ============================================================

// -------------------- 1. TYPED IDENTIFIERS --------------------

record CustomerId(int value) {
    public CustomerId {
        if (value <= 0) {
            throw new IllegalArgumentException("Invalid Customer ID");
        }
    }
}

record BookingId(int value) {
    public BookingId {
        if (value <= 0) {
            throw new IllegalArgumentException("Invalid Booking ID");
        }
    }
}

record ParkingSpotId(int value) {
    public ParkingSpotId {
        if (value <= 0) {
            throw new IllegalArgumentException("Invalid Parking Spot ID");
        }
    }
}

record PaymentId(int value) {
    public PaymentId {
        if (value <= 0) {
            throw new IllegalArgumentException("Invalid Payment ID");
        }
    }
}

// -------------------- 2. IMMUTABLE MONEY VALUE OBJECT --------------------

record Money(long paise, String currency) {
    public Money {
        if (paise < 0) {
            throw new IllegalArgumentException("Money cannot be negative");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Currency cannot be empty");
        }
        currency = currency.trim().toUpperCase(Locale.ROOT);
    }

    public Money plus(Money other) {
        checkCurrency(other);
        return new Money(Math.addExact(paise, other.paise), currency);
    }

    public Money minus(Money other) {
        checkCurrency(other);
        if (paise < other.paise) {
            throw new IllegalArgumentException("Insufficient amount");
        }
        return new Money(paise - other.paise, currency);
    }

    public Money times(long quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("Quantity cannot be negative");
        }
        return new Money(Math.multiplyExact(paise, quantity), currency);
    }

    public List<Money> allocate(int parts) {
        if (parts <= 0) {
            throw new IllegalArgumentException("Parts must be greater than zero");
        }

        List<Money> result = new ArrayList<>();
        long base = paise / parts;
        long remainder = paise % parts;

        for (int i = 0; i < parts; i++) {
            long amount = base + (i < remainder ? 1 : 0);
            result.add(new Money(amount, currency));
        }
        return List.copyOf(result);
    }

    private void checkCurrency(Money other) {
        if (other == null || !currency.equals(other.currency)) {
            throw new IllegalArgumentException("Currency mismatch");
        }
    }

    @Override
    public String toString() {
        return String.format(
            Locale.ROOT, "%s %d.%02d", currency, paise / 100, paise % 100
        );
    }
}

// -------------------- 3. CUSTOMER AND VEHICLE --------------------

final class Customer {
    private final CustomerId customerId;
    private final String name;

    public Customer(CustomerId customerId, String name) {
        if (customerId == null || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Invalid customer details");
        }
        this.customerId = customerId;
        this.name = name.trim();
    }

    public CustomerId getCustomerId() {
        return customerId;
    }

    public String getName() {
        return name;
    }
}

record Vehicle(String registrationNumber) {
    public Vehicle {
        if (registrationNumber == null || registrationNumber.isBlank()) {
            throw new IllegalArgumentException("Invalid vehicle number");
        }
        registrationNumber =
            registrationNumber.trim().toUpperCase(Locale.ROOT);
    }
}

// -------------------- 4. PARKING SPOT --------------------

enum SpotStatus {
    AVAILABLE,
    OCCUPIED
}

record ParkingSpotView(
    ParkingSpotId spotId,
    String location,
    SpotStatus status,
    String vehicleNumber
) {}

final class ParkingSpot {
    private final ParkingSpotId spotId;
    private final String location;
    private SpotStatus status;
    private String vehicleNumber;

    public ParkingSpot(ParkingSpotId spotId, String location) {
        if (spotId == null || location == null || location.isBlank()) {
            throw new IllegalArgumentException("Invalid parking spot details");
        }
        this.spotId = spotId;
        this.location = location.trim();
        this.status = SpotStatus.AVAILABLE;
        this.vehicleNumber = null;
    }

    public ParkingSpotId getSpotId() {
        return spotId;
    }

    public String getLocation() {
        return location;
    }

    public synchronized boolean isAvailable() {
        return status == SpotStatus.AVAILABLE;
    }

    // Atomic operation: checking and occupying happen under one lock.
    // Returns false if another request has already occupied this spot.
    public synchronized boolean tryParkVehicle(String registrationNumber) {
        if (registrationNumber == null || registrationNumber.isBlank()) {
            throw new IllegalArgumentException("Invalid vehicle number");
        }
        if (status == SpotStatus.OCCUPIED) {
            return false;
        }

        vehicleNumber =
            registrationNumber.trim().toUpperCase(Locale.ROOT);
        status = SpotStatus.OCCUPIED;
        return true;
    }

    public synchronized void releaseSpot(String expectedVehicleNumber) {
        if (status == SpotStatus.AVAILABLE) {
            throw new IllegalStateException("Parking spot is already available");
        }

        String normalized = expectedVehicleNumber == null
            ? ""
            : expectedVehicleNumber.trim().toUpperCase(Locale.ROOT);

        if (!Objects.equals(vehicleNumber, normalized)) {
            throw new IllegalStateException(
                "The vehicle occupying this spot does not match"
            );
        }

        vehicleNumber = null;
        status = SpotStatus.AVAILABLE;
    }

    public synchronized ParkingSpotView getSnapshot() {
        return new ParkingSpotView(
            spotId, location, status, vehicleNumber
        );
    }
}

// -------------------- 5. DESIGN BY CONTRACT: ALLOCATOR --------------------

/**
 * Contract for parking-space allocation.
 *
 * Preconditions:
 * - spots must not be null.
 * - vehicleNumber must not be null or blank.
 * - Every element in spots must be a non-null ParkingSpot.
 *
 * Postconditions:
 * - Returns a spot only if this call successfully occupied it
 *   for vehicleNumber.
 * - A returned spot must report OCCUPIED and contain the same
 *   normalized vehicle number.
 * - Returns null when no spot can be allocated.
 *
 * Invariants:
 * - A parking spot cannot be occupied by two vehicles at once.
 * - Allocation must not change the state of a spot when it fails.
 */
interface SpotAllocator {
    ParkingSpot allocate(Collection<ParkingSpot> spots, String vehicleNumber);
}

// Strategy 1: choose the first available spot in collection order.
final class FirstAvailableAllocator implements SpotAllocator {
    @Override
    public ParkingSpot allocate(
        Collection<ParkingSpot> spots,
        String vehicleNumber
    ) {
        validateArguments(spots, vehicleNumber);

        for (ParkingSpot spot : spots) {
            if (spot.tryParkVehicle(vehicleNumber)) {
                return spot;
            }
        }
        return null;
    }

    static void validateArguments(
        Collection<ParkingSpot> spots,
        String vehicleNumber
    ) {
        if (spots == null) {
            throw new IllegalArgumentException("Parking spots cannot be null");
        }
        if (vehicleNumber == null || vehicleNumber.isBlank()) {
            throw new IllegalArgumentException("Invalid vehicle number");
        }
        for (ParkingSpot spot : spots) {
            if (spot == null) {
                throw new IllegalArgumentException(
                    "Parking spot collection cannot contain null"
                );
            }
        }
    }
}

// Strategy 2: choose the available spot with the lowest numeric ID.
final class LowestIdAllocator implements SpotAllocator {
    @Override
    public ParkingSpot allocate(
        Collection<ParkingSpot> spots,
        String vehicleNumber
    ) {
        FirstAvailableAllocator.validateArguments(spots, vehicleNumber);

        List<ParkingSpot> ordered = new ArrayList<>(spots);
        ordered.sort(Comparator.comparingInt(s -> s.getSpotId().value()));

        for (ParkingSpot spot : ordered) {
            if (spot.tryParkVehicle(vehicleNumber)) {
                return spot;
            }
        }
        return null;
    }
}

// Strategy 3: prefer a configured location; otherwise use any available spot.
final class PreferredLocationAllocator implements SpotAllocator {
    private final String preferredLocation;

    public PreferredLocationAllocator(String preferredLocation) {
        if (preferredLocation == null || preferredLocation.isBlank()) {
            throw new IllegalArgumentException("Preferred location is required");
        }
        this.preferredLocation = preferredLocation.trim();
    }

    @Override
    public ParkingSpot allocate(
        Collection<ParkingSpot> spots,
        String vehicleNumber
    ) {
        FirstAvailableAllocator.validateArguments(spots, vehicleNumber);

        for (ParkingSpot spot : spots) {
            if (spot.getLocation().equalsIgnoreCase(preferredLocation)
                && spot.tryParkVehicle(vehicleNumber)) {
                return spot;
            }
        }

        for (ParkingSpot spot : spots) {
            if (!spot.getLocation().equalsIgnoreCase(preferredLocation)
                && spot.tryParkVehicle(vehicleNumber)) {
                return spot;
            }
        }
        return null;
    }
}

// Intentionally defective implementation for contract testing.
// It returns an occupied spot without successfully allocating it.
final class SaboteurAllocator implements SpotAllocator {
    @Override
    public ParkingSpot allocate(
        Collection<ParkingSpot> spots,
        String vehicleNumber
    ) {
        FirstAvailableAllocator.validateArguments(spots, vehicleNumber);
        for (ParkingSpot spot : spots) {
            if (!spot.isAvailable()) {
                return spot; // Contract violation: returns an occupied spot.
            }
        }
        return null;
    }
}

// -------------------- 6. PAYMENT AND BOOKING --------------------

record Payment(
    PaymentId paymentId,
    BookingId bookingId,
    Money amount,
    boolean successful
) {
    public Payment {
        if (paymentId == null || bookingId == null || amount == null) {
            throw new IllegalArgumentException("Invalid payment details");
        }
    }
}

enum BookingStatus {
    PENDING,
    CONFIRMED,
    CANCELLED
}

final class Booking {
    private final BookingId bookingId;
    private final CustomerId customerId;
    private final ParkingSpotId spotId;
    private final String vehicleNumber;
    private final Money fare;
    private BookingStatus status;
    private Payment payment;

    public Booking(
        BookingId bookingId,
        CustomerId customerId,
        ParkingSpotId spotId,
        String vehicleNumber,
        Money fare
    ) {
        if (bookingId == null || customerId == null || spotId == null
            || vehicleNumber == null || vehicleNumber.isBlank()
            || fare == null) {
            throw new IllegalArgumentException("Invalid booking details");
        }

        this.bookingId = bookingId;
        this.customerId = customerId;
        this.spotId = spotId;
        this.vehicleNumber =
            vehicleNumber.trim().toUpperCase(Locale.ROOT);
        this.fare = fare;
        this.status = BookingStatus.PENDING;
        this.payment = null;
    }

    public void attachPayment(Payment payment) {
        if (status != BookingStatus.PENDING) {
            throw new IllegalStateException(
                "Payment can only be attached to a pending booking"
            );
        }
        if (payment == null || !payment.successful()) {
            throw new IllegalArgumentException("Payment was unsuccessful");
        }
        if (!payment.bookingId().equals(bookingId)) {
            throw new IllegalArgumentException(
                "Payment belongs to another booking"
            );
        }
        if (!payment.amount().equals(fare)) {
            throw new IllegalArgumentException(
                "Payment amount does not match booking fare"
            );
        }

        this.payment = payment;
        this.status = BookingStatus.CONFIRMED;
    }

    // Package-private: Waypoint controls the booking lifecycle.
    void cancelAfterSpotRelease() {
        if (status != BookingStatus.CONFIRMED) {
            throw new IllegalStateException(
                "Only confirmed bookings can be cancelled"
            );
        }
        status = BookingStatus.CANCELLED;
    }

    public BookingId getBookingId() { return bookingId; }
    public CustomerId getCustomerId() { return customerId; }
    public ParkingSpotId getSpotId() { return spotId; }
    public String getVehicleNumber() { return vehicleNumber; }
    public Money getFare() { return fare; }
    public BookingStatus getStatus() { return status; }
    public Payment getPayment() { return payment; }
}

// -------------------- 7. WAYPOINT APPLICATION SERVICE --------------------

final class Waypoint {
    private final Map<CustomerId, Customer> customers = new HashMap<>();
    private final Map<ParkingSpotId, ParkingSpot> spots = new LinkedHashMap<>();
    private final Map<BookingId, Booking> bookings = new LinkedHashMap<>();
    private final Map<String, CustomerId> registeredVehicles = new HashMap<>();

    private final SpotAllocator allocator;
    private int bookingCounter = 1;
    private int paymentCounter = 1;

    public Waypoint(SpotAllocator allocator) {
        if (allocator == null) {
            throw new IllegalArgumentException("SpotAllocator cannot be null");
        }
        this.allocator = allocator;
    }

    public synchronized void registerCustomer(Customer customer) {
        if (customer == null) {
            throw new IllegalArgumentException("Customer cannot be null");
        }
        if (customers.containsKey(customer.getCustomerId())) {
            throw new IllegalArgumentException("Customer already registered");
        }
        customers.put(customer.getCustomerId(), customer);
    }

    public synchronized void addParkingSpot(ParkingSpot spot) {
        if (spot == null) {
            throw new IllegalArgumentException("Parking spot cannot be null");
        }
        if (spots.containsKey(spot.getSpotId())) {
            throw new IllegalArgumentException("Parking spot already exists");
        }
        spots.put(spot.getSpotId(), spot);
    }

    public synchronized void registerVehicle(
        CustomerId customerId,
        String vehicleNumber
    ) {
        if (customerId == null || !customers.containsKey(customerId)) {
            throw new IllegalArgumentException("Customer not found");
        }
        Vehicle vehicle = new Vehicle(vehicleNumber);

        if (registeredVehicles.containsKey(vehicle.registrationNumber())) {
            throw new IllegalArgumentException("Vehicle already registered");
        }
        registeredVehicles.put(vehicle.registrationNumber(), customerId);
    }

    public synchronized List<ParkingSpotView> getParkingSpots() {
        List<ParkingSpotView> result = new ArrayList<>();
        for (ParkingSpot spot : spots.values()) {
            result.add(spot.getSnapshot());
        }
        return List.copyOf(result);
    }

    public synchronized Booking reserve(
        CustomerId customerId,
        String vehicleNumber,
        int hours,
        Money hourlyRate
    ) {
        if (customerId == null || !customers.containsKey(customerId)) {
            throw new IllegalArgumentException("Customer not found");
        }
        if (hours <= 0) {
            throw new IllegalArgumentException(
                "Booking hours must be greater than zero"
            );
        }
        if (hourlyRate == null) {
            throw new IllegalArgumentException("Hourly rate cannot be null");
        }

        Vehicle vehicle = new Vehicle(vehicleNumber);
        CustomerId owner =
            registeredVehicles.get(vehicle.registrationNumber());

        if (!customerId.equals(owner)) {
            throw new IllegalArgumentException(
                "Vehicle is not registered to this customer"
            );
        }

        // A vehicle may occupy only one parking spot at a time.
        for (ParkingSpot existingSpot : spots.values()) {
            ParkingSpotView view = existingSpot.getSnapshot();
            if (view.status() == SpotStatus.OCCUPIED
                && vehicle.registrationNumber().equals(view.vehicleNumber())) {
                throw new IllegalStateException(
                    "Vehicle is already parked"
                );
            }
        }

        Money totalFare = hourlyRate.times(hours);
        BookingId bookingId = new BookingId(bookingCounter);
        PaymentId paymentId = new PaymentId(paymentCounter);

        ParkingSpot allocatedSpot =
            allocator.allocate(spots.values(), vehicle.registrationNumber());

        if (allocatedSpot == null) {
            throw new IllegalStateException("No parking spot is available");
        }

        boolean bookingStored = false;
        try {
            Booking booking = new Booking(
                bookingId,
                customerId,
                allocatedSpot.getSpotId(),
                vehicle.registrationNumber(),
                totalFare
            );

            // Demonstration only: real applications must call a payment provider.
            Payment payment = new Payment(
                paymentId, bookingId, totalFare, true
            );

            booking.attachPayment(payment);
            bookings.put(bookingId, booking);
            bookingStored = true;

            bookingCounter++;
            paymentCounter++;
            return booking;
        } finally {
            // If any step after allocation fails, release the allocated spot.
            if (!bookingStored) {
                allocatedSpot.releaseSpot(vehicle.registrationNumber());
            }
        }
    }

    public synchronized void cancelBooking(BookingId bookingId) {
        if (bookingId == null) {
            throw new IllegalArgumentException("Booking ID cannot be null");
        }

        Booking booking = bookings.get(bookingId);
        if (booking == null) {
            throw new IllegalArgumentException("Booking not found");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalStateException(
                "Only confirmed bookings can be cancelled"
            );
        }

        ParkingSpot spot = spots.get(booking.getSpotId());
        if (spot == null) {
            throw new IllegalStateException(
                "Booking refers to a missing parking spot"
            );
        }

        // Release validates the occupying vehicle before changing spot state.
        spot.releaseSpot(booking.getVehicleNumber());
        booking.cancelAfterSpotRelease();
    }

    public synchronized void displayBookings() {
        System.out.println("\n----- BOOKING DETAILS -----");
        if (bookings.isEmpty()) {
            System.out.println("No bookings found.");
        }

        for (Booking booking : bookings.values()) {
            System.out.println("Booking ID: " + booking.getBookingId().value());
            System.out.println("Customer ID: " + booking.getCustomerId().value());
            System.out.println("Parking Spot ID: " + booking.getSpotId().value());
            System.out.println("Vehicle Number: " + booking.getVehicleNumber());
            System.out.println("Fare: " + booking.getFare());
            System.out.println("Booking Status: " + booking.getStatus());
            System.out.println("---------------------------");
        }
    }
}

// -------------------- 8. REUSABLE CONTRACT TEST SUITE --------------------

final class SpotAllocatorContractTests {
    private SpotAllocatorContractTests() {}

    public static void run(String testName, SpotAllocator allocator) {
        testValidAllocation(testName, allocator);
        testNoAvailableSpot(testName, allocator);
        testInvalidVehicle(testName, allocator);
    }

    private static void testValidAllocation(
        String testName,
        SpotAllocator allocator
    ) {
        ParkingSpot first = new ParkingSpot(
            new ParkingSpotId(1), "A"
        );
        ParkingSpot second = new ParkingSpot(
            new ParkingSpotId(2), "B"
        );

        ParkingSpot allocated = allocator.allocate(
            List.of(first, second), "TS09AB1234"
        );

        check(allocated != null,
            testName + ": valid allocation must return a spot");

        ParkingSpotView view = allocated.getSnapshot();
        check(view.status() == SpotStatus.OCCUPIED,
            testName + ": returned spot must be occupied");

        check("TS09AB1234".equals(view.vehicleNumber()),
            testName + ": returned spot must contain the requested vehicle");
    }

    private static void testNoAvailableSpot(
        String testName,
        SpotAllocator allocator
    ) {
        ParkingSpot occupied = new ParkingSpot(
            new ParkingSpotId(3), "C"
        );
        check(occupied.tryParkVehicle("TS01AA1111"),
            "Test setup: spot should become occupied");

        ParkingSpot result = allocator.allocate(
            List.of(occupied), "TS09AB1234"
        );

        check(result == null,
            testName + ": must return null when no spot is available");

        check("TS01AA1111".equals(
            occupied.getSnapshot().vehicleNumber()),
            testName + ": must not replace the existing vehicle");
    }

    private static void testInvalidVehicle(
        String testName,
        SpotAllocator allocator
    ) {
        ParkingSpot spot = new ParkingSpot(
            new ParkingSpotId(4), "D"
        );

        boolean rejected = false;
        try {
            allocator.allocate(List.of(spot), " ");
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }

        check(rejected,
            testName + ": blank vehicle number must be rejected");
        check(spot.isAvailable(),
            testName + ": invalid input must not change spot state");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}

// -------------------- 9. MAIN CLASS --------------------

public class WaypointDemo {

    private static void runContractTests() {
        System.out.println("----- CONTRACT TESTS -----");

        SpotAllocatorContractTests.run(
            "FirstAvailableAllocator",
            new FirstAvailableAllocator()
        );
        System.out.println("FirstAvailableAllocator: PASS");

        SpotAllocatorContractTests.run(
            "LowestIdAllocator",
            new LowestIdAllocator()
        );
        System.out.println("LowestIdAllocator: PASS");

        SpotAllocatorContractTests.run(
            "PreferredLocationAllocator",
            new PreferredLocationAllocator("Bachupally")
        );
        System.out.println("PreferredLocationAllocator: PASS");

        // Demonstrate that the common suite catches the saboteur.
        SpotAllocator saboteur = new SaboteurAllocator();
        ParkingSpot occupied = new ParkingSpot(
            new ParkingSpotId(90), "Saboteur Test"
        );
        occupied.tryParkVehicle("TS00ZZ0000");

        boolean detected = false;
        try {
            ParkingSpot returned = saboteur.allocate(
                List.of(occupied), "TS09AB1234"
            );

            // Contract assertion: returned spot must belong to requested vehicle.
            if (returned != null) {
                ParkingSpotView view = returned.getSnapshot();
                if (view.status() != SpotStatus.OCCUPIED
                    || !"TS09AB1234".equals(view.vehicleNumber())) {
                    throw new AssertionError(
                        "Saboteur violated allocation postcondition"
                    );
                }
            }
        } catch (AssertionError expected) {
            detected = true;
        }

        if (detected) {
            System.out.println("SaboteurAllocator: DETECTED (expected failure)");
        } else {
            throw new AssertionError("Contract suite failed to detect saboteur");
        }
    }

    public static void main(String[] args) {
        runContractTests();

        System.out.println("\n===== WAYPOINT SMART PARKING SYSTEM =====");

        Waypoint waypoint = new Waypoint(
            new FirstAvailableAllocator()
        );

        // Step 1: Register customer.
        Customer customer = new Customer(
            new CustomerId(101), "Ramya"
        );
        waypoint.registerCustomer(customer);
        System.out.println("\nCustomer registered successfully.");

        // Step 2: Add parking spots.
        waypoint.addParkingSpot(new ParkingSpot(
            new ParkingSpotId(201), "Bachupally"
        ));
        waypoint.addParkingSpot(new ParkingSpot(
            new ParkingSpotId(202), "Nizampet"
        ));
        System.out.println("Parking spots added successfully.");

        // Step 3: Register vehicle with its owner.
        waypoint.registerVehicle(
            new CustomerId(101), "TS09AB1234"
        );
        System.out.println("Vehicle registered successfully.");

        // Step 4: Display availability.
        displayAvailability(waypoint, "PARKING AVAILABILITY");

        // Step 5: Reserve parking.
        System.out.println("\n----- BOOKING PARKING -----");
        Booking booking = waypoint.reserve(
            new CustomerId(101),
            "TS09AB1234",
            2,
            new Money(5000, "INR") // Rs. 50 per hour
        );

        System.out.println(
            "Booking ID: " + booking.getBookingId().value()
        );
        System.out.println("Total Fare: " + booking.getFare());
        System.out.println(
            "Payment Status: " + booking.getPayment().successful()
        );
        System.out.println("Booking Status: " + booking.getStatus());
        System.out.println(
            "Allocated Spot ID: " + booking.getSpotId().value()
        );

        // Step 6: Attempt to book the same vehicle again.
        System.out.println("\n----- TRYING DUPLICATE VEHICLE BOOKING -----");
        try {
            waypoint.reserve(
                new CustomerId(101),
                "TS09AB1234",
                1,
                new Money(5000, "INR")
            );
            throw new AssertionError(
                "Duplicate vehicle booking should have been rejected"
            );
        } catch (IllegalStateException expected) {
            System.out.println(
                "Booking failed: " + expected.getMessage()
            );
        }

        // Step 7: Attempt booking with another customer's vehicle.
        System.out.println("\n----- TESTING VEHICLE OWNERSHIP -----");
        try {
            waypoint.reserve(
                new CustomerId(101),
                "TS00XX0000",
                1,
                new Money(5000, "INR")
            );
        } catch (IllegalArgumentException expected) {
            System.out.println(
                "Ownership validation passed: " + expected.getMessage()
            );
        }

        // Step 8: Cancel booking.
        System.out.println("\n----- CANCELLING BOOKING -----");
        waypoint.cancelBooking(booking.getBookingId());
        System.out.println(
            "Booking Status After Cancellation: " + booking.getStatus()
        );

        // Step 9: Display availability after cancellation.
        displayAvailability(
            waypoint, "PARKING AVAILABILITY AFTER CANCELLATION"
        );

        // Step 10: Display bookings.
        waypoint.displayBookings();

        System.out.println("\nAll demonstration steps completed.");
    }

    private static void displayAvailability(
        Waypoint waypoint,
        String heading
    ) {
        System.out.println("\n----- " + heading + " -----");
        for (ParkingSpotView view : waypoint.getParkingSpots()) {
            System.out.println("Spot ID: " + view.spotId().value());
            System.out.println("Location: " + view.location());
            System.out.println("Status: " + view.status());
            System.out.println("---------------------------");
        }
    }
}
