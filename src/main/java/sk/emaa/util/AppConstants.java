package sk.emaa.util;

public final class AppConstants {

    private AppConstants() {
        // Zamedzí vytvoreniu inštancie
    }
    
    public static final String paymentType_monthly = "MONTHLY";
    public static final String paymentType_yearly = "YEARLY";
    public static final String paymentType_credit = "CREDIT";
    public static final String paymentType_noPayment = "NO_PAYMENT";
    
    // druh záznamu v credit_transaction
    public static final String TRANSACTION_TYPE_PAYMENT = "PAYMENT";
    public static final String TRANSACTION_TYPE_TOP_UP = "TOP_UP";
    public static final String TRANSACTION_TYPE_DEDUCTION = "DEDUCTION";
    public static final String TRANSACTION_TYPE_REFUND = "REFUND";
    
    public static final String PROGRAM_TYPE_CONTINUOUS = "CONTINUOUS";
    public static final String PROGRAM_TYPE_COURSE = "COURSE";
    
}
