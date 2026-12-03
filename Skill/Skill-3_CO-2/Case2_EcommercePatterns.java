import java.util.*;

interface Payment {
    void pay(double amount);
}

class CardPayment implements Payment {

    public void pay(double amount) {
        System.out.println("Card Payment: " + amount);
    }
}

class UpiPayment implements Payment {

    public void pay(double amount) {
        System.out.println("UPI Payment: " + amount);
    }
}

interface Discount {
    double apply(double amount);
}

class NoDiscount implements Discount {

    public double apply(double amount) {
        return amount;
    }
}

class TenPercentDiscount implements Discount {

    public double apply(double amount) {
        return amount * 0.90;
    }
}

record Product(String name, double price) {}

interface ProductFactory {
    Product create();
}

class BookFactory implements ProductFactory {

    public Product create() {
        return new Product("Java Book", 500);
    }
}

class GadgetFactory implements ProductFactory {

    public Product create() {
        return new Product("Headphones", 1500);
    }
}

class Order {

    String customer;
    List<Product> products;
    String address;

    private Order(Builder builder) {
        customer = builder.customer;
        products = List.copyOf(builder.products);
        address = builder.address;
    }

    static class Builder {

        String customer;
        String address;
        List<Product> products = new ArrayList<>();

        Builder customer(String customer) {
            this.customer = customer;
            return this;
        }

        Builder address(String address) {
            this.address = address;
            return this;
        }

        Builder add(Product product) {
            products.add(product);
            return this;
        }

        Order build() {

            if (customer == null ||
                address == null ||
                products.isEmpty()) {
                throw new IllegalStateException("Incomplete Order");
            }

            return new Order(this);
        }
    }
}

public class Case2_EcommercePatterns {

    public static void main(String[] args) {

        ProductFactory factory = new BookFactory();

        Product product = factory.create();

        Order order = new Order.Builder()
            .customer("C01")
            .address("Hyderabad")
            .add(product)
            .build();

        Payment payment = new UpiPayment();

        Discount discount = new TenPercentDiscount();

        double finalAmount =
            discount.apply(product.price());

        payment.pay(finalAmount);

        System.out.println("Customer: " + order.customer);
        System.out.println("Product: " + product.name());
        System.out.println("Final Amount: " + finalAmount);

        System.out.println(
            "Payment and Delivery Combinations: " + (3 * 4)
        );
    }
}
