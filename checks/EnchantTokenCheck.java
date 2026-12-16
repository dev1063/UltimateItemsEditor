package at.dumphey.itemeditor.engine;

import java.util.List;
import java.util.Map;

public class EnchantTokenCheck {
    public static void main(String[] args) throws Exception {
        int[] counts = new int[3];
        for (int roll = 0; roll < 100; roll++) for (int risk = 0; risk < 100; risk++) {
            counts[VanillaEnchantAcquisition.outcome(roll, risk, 65, 15).ordinal()]++;
        }
        if (counts[0] != 6500 || counts[1] != 525 || counts[2] != 2975) throw new AssertionError();
        if (VanillaEnchantAcquisition.outcome(99, 0, 100, 100) != VanillaEnchantAcquisition.Outcome.SUCCESS)
            throw new AssertionError();
        ParseContext token = new ParseContext(null, "token");
        VanillaEnchantAcquisition.validateToken(Map.of("methods", List.of("anvil", "hands"),
                "success-percent", 65, "destruction-percent", 15), token);
        for (Map<String, Object> invalid : List.<Map<String, Object>>of(Map.of("material", "NO_SUCH_ITEM"),
                Map.of("methods", List.of("drop")), Map.of("success-percent", 101), Map.of("destruction-percent", 2.5))) {
            try {
                VanillaEnchantAcquisition.validateToken(invalid, token);
                throw new AssertionError("Invalid token accepted: " + invalid);
            } catch (ConfigException expected) {
                // Invalid definitions must fail before an item is generated.
            }
        }
        System.out.println("Roll boundaries and token validation OK");
    }
}
