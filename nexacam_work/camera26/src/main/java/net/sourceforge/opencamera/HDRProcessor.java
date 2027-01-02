package net.sourceforge.opencamera;

public class HDRProcessor {
    public static boolean sceneIsLowLight(int iso, long exposureTime) {
        return iso >= 1100 && exposureTime >= 1000000000L / 59;
    }
}
