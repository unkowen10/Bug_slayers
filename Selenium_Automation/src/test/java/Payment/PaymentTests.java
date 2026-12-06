package Payment;

import Base.BaseTest;
import Pages.CheckoutPage;
import Pages.PassengerPage;
import Pages.SearchResultsPage;
import Utilities.TestData;
import org.testng.Assert;
import org.testng.SkipException;
import org.testng.annotations.Test;

public class PaymentTests extends BaseTest {


    public static volatile String bookingReference = "";

    public static volatile String invoiceNumber = "";

    @Test(priority = 1,
            description = "TC07 Verify checkout summary, passenger information and total price",
            retryAnalyzer = BaseTest.RetryAnalyzer.class,
            groups = {"payment"})
    public void tc07_checkoutSummaryIsCorrect() {
        CheckoutPage checkout = openFilledCheckout();

        String reference = checkout.getBookingReference();
        Assert.assertTrue(reference.matches("FL-[A-Z0-9]{8}"),
                "The checkout page shows no booking reference in the expected FL-XXXXXXXX form. Found: '" + reference
                        + "'. URL: " + currentUrl());

        Assert.assertTrue(checkout.showsRoute(TestData.FROM_CODE, TestData.TO_CODE),
                "The checkout summary does not show the booked route " + TestData.FROM_CODE + "->" + TestData.TO_CODE
                        + ". URL: " + currentUrl());
        Assert.assertTrue(checkout.showsName(TestData.GUEST_FIRST_NAME, TestData.GUEST_LAST_NAME),
                "The checkout summary does not show the guest name that was entered.");

        double adultPrice = checkout.getAdultPrice();
        double flightPrice = checkout.getFlightPrice();
        double taxes = checkout.getTaxes();
        double total = checkout.getTotalPrice();

        Assert.assertTrue(flightPrice > 0,
                "The price breakdown shows no flight price. Total read: " + total);
        Assert.assertTrue(taxes > 0,
                "The price breakdown shows no taxes and fees. Total read: " + total);
        Assert.assertTrue(total > 0,
                "The checkout summary shows no total price.");

        Assert.assertTrue(total + 0.05 >= flightPrice,
                "The total price is lower than the flight price. Flight price: " + flightPrice
                        + ", taxes: " + taxes + ", total: " + total);
        Assert.assertTrue(total <= flightPrice + taxes + 0.05,
                "The total price is higher than flight price plus taxes and fees. Flight price: " + flightPrice
                        + ", taxes: " + taxes + ", total: " + total);
        if (adultPrice > 0) {

            Assert.assertEquals(adultPrice, flightPrice + taxes, 0.05,
                    "The per-adult price does not equal the flight price plus taxes and fees. Adult: " + adultPrice
                            + ", flight: " + flightPrice + ", taxes: " + taxes);
        }
    }

    @Test(priority = 2,
            description = "TC08 Verify successful payment using the supported sandbox payment method",
            retryAnalyzer = BaseTest.RetryAnalyzer.class,
            groups = {"payment"})
    public void tc08_sandboxPaymentConfirmsBooking() {
        if ("stripe".equalsIgnoreCase(TestData.PAYMENT_METHOD)) {
            throw new SkipException("SKIPPED: 'stripe' was requested. The demo hands the payment to the Stripe "
                    + "sandbox hosted page, which needs a test card. This framework never enters card data, so the "
                    + "Stripe leg is out of scope. Run with the default -DpaymentMethod=paylater to confirm a booking "
                    + "inside the demo.");
        }

        CheckoutPage checkout = openFilledCheckout();

        PassengerPage passenger = new PassengerPage(driver);
        Assert.assertTrue(passenger.isPaymentMethodAvailable("Pay Later"),
                "The 'Pay Later' sandbox method is not offered on this booking page. URL: " + currentUrl());
        passenger.selectPaymentMethod("Pay Later");
        passenger.acceptTerms();

        String reference = checkout.getBookingReference();
        Assert.assertTrue(reference.matches("FL-[A-Z0-9]{8}"),
                "No booking reference was shown before confirming. Found: '" + reference + "'.");

        passenger.clickConfirmBooking();
        String outcome = checkout.waitForBookingOutcome(TestData.LONG_WAIT + 30);

        if ("error".equals(outcome)) {
            Assert.fail("The site rejected the booking. Message: " + checkout.getErrorMessage()
                    + " | URL: " + currentUrl());
        }
        Assert.assertEquals(outcome, "confirmed",
                "Confirming the booking did not produce a confirmation within " + (TestData.LONG_WAIT + 30)
                        + "s. URL: " + currentUrl() + " | page text: " + excerpt(bodyText()));

        String success = checkout.getSuccessMessage();

        String invoice = checkout.waitForInvoiceNumber(20);
        Assert.assertFalse(invoice.isEmpty(),
                "The booking was confirmed but the site showed no invoice / booking id on the confirmation. URL: "
                        + currentUrl() + " | page text: " + excerpt(bodyText()));
        Assert.assertTrue(checkout.isConfirmationPage(),
                "The booking was confirmed but the page is not the site's confirmation / invoice view. URL: "
                        + currentUrl());

        invoiceNumber = invoice;
        bookingReference = reference;
        Assert.assertTrue(success.isEmpty() || success.toLowerCase().contains("success")
                        || success.toLowerCase().contains("confirm") || success.toLowerCase().contains("thank"),
                "The confirmation banner does not read like a success message. Banner text: " + success);
    }


    private CheckoutPage openFilledCheckout() {
        SearchResultsPage results = new SearchResultsPage(driver).openWithTestData();
        Assert.assertTrue(results.hasResults(),
                "No flight is available for the checkout scenarios. URL: " + currentUrl());
        results.selectFirstFlightThatStaysOnSite();

        PassengerPage passenger = new PassengerPage(driver).advanceToTravelerStep();
        passenger.fillGuestDetails();
        passenger.fillPassengerDetails();

        Assert.assertFalse(passenger.hasValidationError(),
                "The booking page reports a validation error before the booking is submitted: "
                        + passenger.getValidationMessage());
        return new CheckoutPage(driver);
    }

    private String excerpt(String text) {
        String flat = text.replace("\n", " | ");
        return flat.length() > 800 ? flat.substring(0, 800) + "..." : flat;
    }
}
