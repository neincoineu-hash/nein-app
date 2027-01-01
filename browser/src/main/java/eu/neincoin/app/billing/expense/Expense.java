package eu.neincoin.app.billing.expense;

public final class Expense {
    public long id;
    public String title = "";
    public String date = "";
    public Double amount;
    public double excluded;
    public String category = "";
    public String imagePath = "";

    public Expense() {}

    public Expense(String title, String date, Double amount, double excluded,
                   String category, String imagePath) {
        this.title = title;
        this.date = date;
        this.amount = amount;
        this.excluded = excluded;
        this.category = category;
        this.imagePath = imagePath;
    }

    public double net() {
        return (amount == null ? 0 : amount) - excluded;
    }
}
