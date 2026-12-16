package at.dumphey.itemeditor.engine;

import java.util.List;
import java.util.Map;

public class EnchantTokenCheck {
    public static void main(String[] args) throws Exception {
        int[] counts = new int[3];
        for (int roll = 0; roll < 100; roll++) {
            counts[VanillaEnchantAcquisition.outcome(roll, 65, 15).ordinal()]++;
        }
        if (counts[0] != 65 || counts[1] != 15 || counts[2] != 20) throw new AssertionError();
        if (VanillaEnchantAcquisition.outcome(99, 100, 0) != VanillaEnchantAcquisition.Outcome.SUCCESS)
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
