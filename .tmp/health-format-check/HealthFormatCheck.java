import eu.bcz.micetpvp.postmatchinv.PostMatchHealthFormatter;
class HealthFormatCheck {
    public static void main(String[] args) {
        double[] values = {9.1235341314, 9.129, 9.0, 9.1, 0.0};
        for (double value : values) {
            System.out.println(value + " -> " + PostMatchHealthFormatter.format(value));
        }
    }
}
