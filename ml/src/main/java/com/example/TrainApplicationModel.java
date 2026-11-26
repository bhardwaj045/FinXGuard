package com.example;

import java.io.File;
import java.io.FileOutputStream;
import java.io.ObjectOutputStream;
import java.util.Random;

import smile.classification.LogisticRegression;

public class TrainApplicationModel {

    public static void main(String[] args) throws Exception {

        System.out.println("=== FinXGuard Application ML Model Training ===");

        final int numLegit = 6000;
        final int numFraud = 1500;
        final int total = numLegit + numFraud;
        final int features = 10;

        double[][] x = new double[total][features];
        int[] y = new int[total];

        Random rand = new Random(42);

        // =========================================================
        // 1. LEGITIMATE TRANSACTIONS
        // =========================================================
        for (int i = 0; i < numLegit; i++) {

            double currentAmount;
            long priorApprovedCount;
            double userBaselineAmount;
            double amountDeviationRatio;

            if (rand.nextDouble() < 0.25) {
                priorApprovedCount = 0;
                userBaselineAmount = 0.0;
                currentAmount = 20.0 + rand.nextDouble() * 300.0;
                amountDeviationRatio = 1.0;
            } else {
                priorApprovedCount = 3 + rand.nextInt(25);
                userBaselineAmount = 100.0 + rand.nextDouble() * 400.0;
                double multiplier = 0.40 + rand.nextDouble() * 1.8;
                currentAmount = userBaselineAmount * multiplier;
                amountDeviationRatio = currentAmount / userBaselineAmount;
            }

            int velocityCount = rand.nextInt(2); // 0 or 1
            double newDevice = rand.nextDouble() < 0.02 ? 1.0 : 0.0;
            double newCountry = rand.nextDouble() < 0.01 ? 1.0 : 0.0;
            double highRiskMerchant = rand.nextDouble() < 0.02 ? 1.0 : 0.0;
            double channelEncoding = rand.nextDouble() < 0.60 ? 1.0 : 0.5;
            double highAmount = amountDeviationRatio >= 10.0 ? 1.0 : 0.0;

            x[i] = new double[]{
                    currentAmount,
                    amountDeviationRatio,
                    (double) velocityCount,
                    newDevice,
                    newCountry,
                    highRiskMerchant,
                    channelEncoding,
                    (double) priorApprovedCount,
                    userBaselineAmount,
                    highAmount
            };

            y[i] = 0;
        }

        // =========================================================
        // 2. FRAUDULENT TRANSACTIONS (Multi-Archetype Fraud Distribution)
        // =========================================================
        for (int i = 0; i < numFraud; i++) {
            int idx = numLegit + i;
            int pattern = rand.nextInt(4);

            double currentAmount;
            double userBaselineAmount;
            double amountDeviationRatio;
            int velocityCount;
            double newDevice;
            double newCountry;
            double highRiskMerchant;
            double channelEncoding = 1.0; // mostly online
            long priorApprovedCount;
            double highAmount;

            switch (pattern) {
                case 0 -> { // Account Takeover & Large Anomalous Burst
                    userBaselineAmount = 100.0 + rand.nextDouble() * 250.0;
                    currentAmount = userBaselineAmount * (12.0 + rand.nextDouble() * 25.0);
                    amountDeviationRatio = currentAmount / userBaselineAmount;
                    velocityCount = 4 + rand.nextInt(6);
                    newDevice = 1.0;
                    newCountry = rand.nextDouble() < 0.60 ? 1.0 : 0.0;
                    highRiskMerchant = rand.nextDouble() < 0.40 ? 1.0 : 0.0;
                    priorApprovedCount = 4 + rand.nextInt(15);
                    highAmount = 1.0;
                }
                case 1 -> { // Rapid Card Testing / High Velocity
                    userBaselineAmount = 50.0 + rand.nextDouble() * 100.0;
                    currentAmount = 150.0 + rand.nextDouble() * 600.0;
                    amountDeviationRatio = currentAmount / userBaselineAmount;
                    velocityCount = 5 + rand.nextInt(6);
                    newDevice = rand.nextDouble() < 0.70 ? 1.0 : 0.0;
                    newCountry = rand.nextDouble() < 0.30 ? 1.0 : 0.0;
                    highRiskMerchant = 1.0;
                    priorApprovedCount = 1 + rand.nextInt(5);
                    highAmount = 0.0;
                }
                case 2 -> { // International Card-Not-Present
                    userBaselineAmount = 200.0 + rand.nextDouble() * 300.0;
                    currentAmount = userBaselineAmount * (4.0 + rand.nextDouble() * 8.0);
                    amountDeviationRatio = currentAmount / userBaselineAmount;
                    velocityCount = 2 + rand.nextInt(4);
                    newDevice = 1.0;
                    newCountry = 1.0;
                    highRiskMerchant = 1.0;
                    priorApprovedCount = 5 + rand.nextInt(20);
                    highAmount = 1.0;
                }
                default -> { // First-Time High-Risk Extraction
                    userBaselineAmount = 0.0;
                    currentAmount = 3000.0 + rand.nextDouble() * 7000.0;
                    amountDeviationRatio = 1.0;
                    velocityCount = 3 + rand.nextInt(4);
                    newDevice = 1.0;
                    newCountry = rand.nextDouble() < 0.70 ? 1.0 : 0.0;
                    highRiskMerchant = 1.0;
                    priorApprovedCount = 0;
                    highAmount = 1.0;
                }
            }

            x[idx] = new double[]{
                    currentAmount,
                    amountDeviationRatio,
                    (double) velocityCount,
                    newDevice,
                    newCountry,
                    highRiskMerchant,
                    channelEncoding,
                    (double) priorApprovedCount,
                    userBaselineAmount,
                    highAmount
            };

            y[idx] = 1;
        }

        // =========================================================
        // 3. STANDARDIZATION
        // =========================================================
        double[] mean = new double[features];
        double[] std = new double[features];

        for (int j = 0; j < features; j++) {
            double sum = 0.0;
            for (int i = 0; i < total; i++) {
                sum += x[i][j];
            }
            mean[j] = sum / total;
        }

        for (int j = 0; j < features; j++) {
            double sum = 0.0;
            for (int i = 0; i < total; i++) {
                double diff = x[i][j] - mean[j];
                sum += diff * diff;
            }
            std[j] = Math.sqrt(sum / total);
            if (std[j] == 0.0) {
                std[j] = 1.0;
            }
        }

        double[][] scaledX = new double[total][features];

        for (int i = 0; i < total; i++) {
            for (int j = 0; j < features; j++) {
                scaledX[i][j] = (x[i][j] - mean[j]) / std[j];
            }
        }

        // =========================================================
        // 4. TRAIN LOGISTIC REGRESSION
        // =========================================================
        LogisticRegression model = LogisticRegression.fit(scaledX, y);

        // =========================================================
        // 5. CREATE MODEL BUNDLE
        // =========================================================
        ModelBundle bundle = new ModelBundle(
                model,
                mean,
                std,
                0.50,
                "app_v1"
        );

        // =========================================================
        // 6. SAVE MODEL
        // =========================================================
        File modelDir = new File("model");
        if (!modelDir.exists()) {
            modelDir.mkdirs();
        }

        File modelFile = new File("model/app_fraud_model.ser");
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(modelFile))) {
            out.writeObject(bundle);
        }

        // Copy to resources
        File resourceDir = new File("src/main/resources/model");
        if (!resourceDir.exists()) {
            resourceDir.mkdirs();
        }

        File resourceFile = new File(resourceDir, "app_fraud_model.ser");
        try (java.io.InputStream in = new java.io.FileInputStream(modelFile);
             java.io.OutputStream out = new java.io.FileOutputStream(resourceFile)) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = in.read(buffer)) != -1) {
                out.write(buffer, 0, length);
            }
        }

        System.out.println("Application Model Trained Successfully.");
        System.out.println("Saved app_fraud_model.ser to model/ and src/main/resources/model/");
    }
}
