import java.util.*;

interface Gateway {
    boolean transfer(String account, double amount);
}

// External Gateway 1
class AlphaGateway {

    boolean makePayment(String id, double amount) {
        System.out.println("Alpha Gateway Payment");
        return amount > 0;
    }
}

// External Gateway 2
class BetaGateway {

    String send(String account, long cents) {
        System.out.println("Beta Gateway Payment");

        return cents > 0 ? "OK" : "FAIL";
    }
}

// Adapter 1
class AlphaAdapter implements Gateway {

    private AlphaGateway gateway;

    AlphaAdapter(AlphaGateway gateway) {
        this.gateway = gateway;
    }

    public boolean transfer(String account, double amount) {
        return gateway.makePayment(account, amount);
    }
}

// Adapter 2
class BetaAdapter implements Gateway {

    private BetaGateway gateway;

    BetaAdapter(BetaGateway gateway) {
        this.gateway = gateway;
    }

    public boolean transfer(String account, double amount) {
        return gateway.send(
            account,
            Math.round(amount * 100)
        ).equals("OK");
    }
}

// Core Transaction
class CoreTransfer implements Gateway {

    public boolean transfer(String account, double amount) {
        return amount > 0;
    }
}

// Decorator
class LoggingDecorator implements Gateway {

    private Gateway next;

    LoggingDecorator(Gateway next) {
        this.next = next;
    }

    public boolean transfer(String account, double amount) {

        System.out.println("Transaction Started");

        boolean result = next.transfer(account, amount);

        System.out.println("Transaction Result: " + result);

        return result;
    }
}

// Proxy
class ValidationProxy implements Gateway {

    private Gateway next;

    ValidationProxy(Gateway next) {
        this.next = next;
    }

    public boolean transfer(String account, double amount) {

        if (account == null ||
            account.isBlank() ||
            amount <= 0) {

            throw new IllegalArgumentException(
                "Invalid Transaction"
            );
        }

        return next.transfer(account, amount);
    }
}

public class Case3_BankingPatterns {

    public static void main(String[] args) {

        Gateway gateway = new ValidationProxy(
            new LoggingDecorator(
                new AlphaAdapter(new AlphaGateway())
            )
        );

        boolean result = gateway.transfer("AC100", 2500);

        System.out.println("Payment Successful: " + result);

        // Composite example
        List<String> accounts = Arrays.asList(
            "AC101", "AC102"
        );

        System.out.println(
            "Number of Child Accounts: " + accounts.size()
        );
    }
}
