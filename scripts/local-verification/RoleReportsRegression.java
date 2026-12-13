package local.hyinit.verify;

import static local.hyinit.verify.RegressionRunner.require;

import cc.irori.refixes.early.util.RoleReports;
import java.lang.reflect.Field;
import java.util.Map;

public final class RoleReportsRegression {
    private RoleReportsRegression() {}

    public static void main(String[] args) throws Exception {
        RoleReports reports = new RoleReports();
        require(reports.first("Kweebec_Missing"), "the first failure of a role was not reported");
        require(!reports.first("Kweebec_Missing"), "a repeated failure of a role was reported again");
        require(reports.first(null) && !reports.first(null), "a role without a name was not reported once");
        int churn = RoleReports.CAPACITY * 40;
        for (int index = 0; index < churn; index++) {
            require(reports.first("Churned_" + index), "a new role name was not reported: Churned_" + index);
            require(!reports.first("Churned_" + index), "a recent role name was reported twice: Churned_" + index);
        }
        Field field = RoleReports.class.getDeclaredField("reported");
        field.setAccessible(true);
        int retained = ((Map<?, ?>) field.get(reports)).size();
        require(retained <= RoleReports.CAPACITY,
                "failed role names kept growing with content churn: " + retained + " retained after " + churn);
        System.out.println("RoleReportsRegression PASS");
    }
}
