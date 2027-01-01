package eu.neincoin.app.billing.invoice;

import java.math.BigDecimal;

public final class Invoice {
    public long id;
    public String number = "";
    public int year;
    public String issueDate = "";
    public String dueDate = "";
    public long employerId;
    public String project = "";
    public String description = "";
    public String place = "";
    public String dateFrom = "";
    public String dateTo = "";
    public BigDecimal amount = BigDecimal.ZERO;
    public String currency = "EUR";
    public BigDecimal vatRate = BigDecimal.ZERO;
    public String vatCategory = "S";
    public String pdfPath = "";
    public String cryptoRecipient = "";
    public String cryptoAsset = "SOL";
    public String cryptoAmount = "";
    public String cryptoRate = "";
    public String cryptoRateCurrency = "";
    public String cryptoRateSource = "";
    public long cryptoRateAt;
    public String paymentReference = "";
    public boolean paid;
    public String paymentSignature = "";
    public long paidAt;

    public boolean hasCryptoPayment() {
        return !cryptoRecipient.isEmpty() && !cryptoAmount.isEmpty() && !paymentReference.isEmpty();
    }

    public boolean hasCryptoRateProvenance() {
        return cryptoRate != null && !cryptoRate.isEmpty()
                && cryptoRateCurrency != null && !cryptoRateCurrency.isEmpty()
                && cryptoRateSource != null && !cryptoRateSource.isEmpty() && cryptoRateAt > 0;
    }

    public boolean isCryptoPaid() {
        return paid && !paymentSignature.isEmpty();
    }
}
