import java.lang.annotation.*;
import java.lang.reflect.*;

// Custom Annotation
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@interface DomainService {}

// Patient Service
@DomainService
class PatientService {

    void registerPatient(String name) {
        System.out.println("Patient Registered: " + name);
    }
}

// Billing Service
@DomainService
class BillingService {

    double calculateBill(double amount) {
        return amount;
    }
}

// Hospital Facade
class HospitalFacade {

    private PatientService patients = new PatientService();

    private BillingService billing = new BillingService();

    void admit(String name, double fee) {

        patients.registerPatient(name);

        System.out.println(
            "Bill Amount: " + billing.calculateBill(fee)
        );
    }
}

// Reflection Validation
public class Case5_HospitalRefactoring {

    static void validateServices(Class<?>... classes) {

        for (Class<?> type : classes) {

            if (type.getDeclaredAnnotation(DomainService.class)
                    == null) {

                throw new AssertionError(
                    type.getName() + " must have @DomainService"
                );
            }
        }
    }

    public static void main(String[] args) {

        validateServices(
            PatientService.class,
            BillingService.class
        );

        HospitalFacade hospital = new HospitalFacade();

        hospital.admit("Ravi", 1200);

        System.out.println(
            "Architecture Validation Successful"
        );
    }
}
