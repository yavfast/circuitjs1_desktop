package com.lushprojects.circuitjs1.client;

import java.util.Random;

public class RandomUtils {

    private final static Random random = new Random();

    public static Random getRandom() {
        return random;
    }
}
