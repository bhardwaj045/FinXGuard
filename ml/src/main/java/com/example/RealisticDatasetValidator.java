package com.example;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class RealisticDatasetValidator {

    public record ValidationMetrics(
            String modelName,
            int totalSamples,
            int totalFraud,
            int totalLegit,
            int tp,
            int fp,
            int tn,
            int fn,
            double precision,
            double recall,
            double specificity,
            double accuracy,
            double f1Score,
            double balancedAccuracy,
            double aucPr,
            double aucRoc,
            double medianLatencyUs,
            double p95LatencyUs,
            double p99LatencyUs
    ) {
        public String toJson() {
            return String.format("""
            {
              "modelName": "%s",
              "totalSamples": %d,
              "totalFraud": %d,
              "totalLegit": %d,
              "confusionMatrix": {
                "tp": %d,
                "fp": %d,
                "tn": %d,
                "fn": %d
              },
              "performanceMetrics": {
                "precision": %.4f,
                "recall": %.4f,
                "specificity": %.4f,
                "accuracy": %.4f,
                "f1Score": %.4f,
                "balancedAccuracy": %.4f,
                "aucPr": %.4f,
                "aucRoc": %.4f
              },
              "latencyMicroseconds": {
                "median": %.3f,
                "p95": %.3f,
                "p99": %.3f
              }
            }
            """, modelName, totalSamples, totalFraud, totalLegit,
                    tp, fp, tn, fn,
                    precision, recall, specificity, accuracy, f1Score, balancedAccuracy, aucPr, aucRoc,
                    medianLatencyUs, p95LatencyUs, p99LatencyUs);
        }
    }

    public record Dataset(double[][] features, int[] labels) {}

    // -------------------------------------------------------------------------
    // 1. Independent Realistic Dataset Generators
    // -------------------------------------------------------------------------

    /**
     * Generates an independent, realistic 10-feature application evaluation dataset.
     * Seed is independent from training seeds to ensure out-of-sample validation.
     */
    public static Dataset generateRealisticApplicationDataset(int totalSamples, double fraudRate, long seed) {
        Random rng = new Random(seed);
        double[][] x = new double[totalSamples][10];
        int[] y = new int[totalSamples];

        int fraudCount = (int) Math.round(totalSamples * fraudRate);

        for (int i = 0; i < totalSamples; i++) {
            boolean isFraud = (i < fraudCount);
            y[i] = isFraud ? 1 : 0;

            if (isFraud) {
                // Fraud archetype generation:
                int pattern = rng.nextInt(4);
                double amount;
                double deviationRatio;
                int velocity;
                boolean newDevice;
                boolean newCountry;
                boolean highRiskMerchant;
                String channel = "WEB";
                long priorTxCount;
                double baselineAmount;
                boolean highAmount;

                switch (pattern) {
                    case 0 -> { // Account Takeover: sudden spike, new device, velocity burst
                        baselineAmount = 100.0 + rng.nextDouble() * 200.0;
                        amount = baselineAmount * (12.0 + rng.nextDouble() * 20.0);
                        deviationRatio = amount / baselineAmount;
                        velocity = 4 + rng.nextInt(6);
                        newDevice = true;
                        newCountry = rng.nextDouble() < 0.50;
                        highRiskMerchant = rng.nextDouble() < 0.30;
                        priorTxCount = 5 + rng.nextInt(15);
                        highAmount = true;
                    }
                    case 1 -> { // Rapid Card Testing / Velocity Burst: multiple rapid transactions
                        baselineAmount = 50.0 + rng.nextDouble() * 50.0;
                        amount = 200.0 + rng.nextDouble() * 500.0;
                        deviationRatio = amount / baselineAmount;
                        velocity = 6 + rng.nextInt(5);
                        newDevice = rng.nextDouble() < 0.40;
                        newCountry = false;
                        highRiskMerchant = true;
                        priorTxCount = 1 + rng.nextInt(5);
                        highAmount = false;
                    }
                    case 2 -> { // International Card-Not-Present: new foreign jurisdiction + high risk category
                        baselineAmount = 250.0 + rng.nextDouble() * 300.0;
                        amount = baselineAmount * (3.0 + rng.nextDouble() * 6.0);
                        deviationRatio = amount / baselineAmount;
                        velocity = 2 + rng.nextInt(3);
                        newDevice = true;
                        newCountry = true;
                        highRiskMerchant = true;
                        priorTxCount = 8 + rng.nextInt(20);
                        highAmount = true;
                    }
                    default -> { // First-Time Fraudulent Extraction
                        baselineAmount = 0.0;
                        amount = 4000.0 + rng.nextDouble() * 6000.0;
                        deviationRatio = 1.0;
                        velocity = 3 + rng.nextInt(4);
                        newDevice = true;
                        newCountry = rng.nextDouble() < 0.60;
                        highRiskMerchant = true;
                        priorTxCount = 0;
                        highAmount = true;
                    }
                }

                x[i] = ApplicationFraudScorer.extractFeatureVector(
                        amount, deviationRatio, velocity, newDevice, newCountry,
                        highRiskMerchant, channel, priorTxCount, baselineAmount, highAmount
                );

            } else {
                // Legitimate Cardholder Behaviors:
                double baselineAmount;
                long priorTxCount;
                double amount;
                double deviationRatio;

                if (rng.nextDouble() < 0.20) {
                    // New legitimate customer
                    priorTxCount = 0;
                    baselineAmount = 0.0;
                    amount = 20.0 + rng.nextDouble() * 300.0;
                    deviationRatio = 1.0;
                } else {
                    // Established customer
                    priorTxCount = 3 + rng.nextInt(30);
                    baselineAmount = 150.0 + rng.nextDouble() * 500.0;
                    double multiplier = 0.30 + rng.nextDouble() * 1.8; // normal spending variance
                    amount = baselineAmount * multiplier;
                    deviationRatio = amount / baselineAmount;
                }

                int velocity = rng.nextInt(2); // 0 or 1
                boolean newDevice = rng.nextDouble() < 0.02; // rare device change
                boolean newCountry = rng.nextDouble() < 0.01; // rare travel
                boolean highRiskMerchant = rng.nextDouble() < 0.02;
                String channel = rng.nextDouble() < 0.60 ? "WEB" : "POS";
                boolean highAmount = amount > 5000.0;

                x[i] = ApplicationFraudScorer.extractFeatureVector(
                        amount, deviationRatio, velocity, newDevice, newCountry,
                        highRiskMerchant, channel, priorTxCount, baselineAmount, highAmount
                );
            }
        }

        // Shuffle dataset reproducibly
        shuffleDataset(x, y, seed);

        return new Dataset(x, y);
    }

    /**
     * Generates an independent realistic 29-feature PCA evaluation dataset (V1..V28, Amount)
     * modeled after the Kaggle Credit Card Fraud distribution.
     */
    public static Dataset generateRealisticKaggleDataset(int totalSamples, double fraudRate, long seed) {
        Random rng = new Random(seed);
        double[][] x = new double[totalSamples][29];
        int[] y = new int[totalSamples];

        int fraudCount = (int) Math.round(totalSamples * fraudRate);

        for (int i = 0; i < totalSamples; i++) {
            boolean isFraud = (i < fraudCount);
            y[i] = isFraud ? 1 : 0;

            for (int j = 0; j < 28; j++) {
                int featureNum = j + 1;
                double val = rng.nextGaussian();

                if (isFraud) {
                    // Discriminative fraud features
                    if (featureNum == 14 || featureNum == 17 || featureNum == 12) {
                        val -= (2.8 + rng.nextDouble() * 2.2);
                    } else if (featureNum == 4 || featureNum == 11) {
                        val += (2.2 + rng.nextDouble() * 1.8);
                    } else if (featureNum == 10 || featureNum == 16) {
                        val -= (1.8 + rng.nextDouble() * 1.5);
                    }
                }
                x[i][j] = val;
            }

            // Amount (Feature 29 at index 28)
            double amount = isFraud ? (250.0 + rng.nextDouble() * 1200.0) : (10.0 + rng.nextDouble() * 180.0);
            x[i][28] = amount;
        }

        shuffleDataset(x, y, seed);

        return new Dataset(x, y);
    }

    // -------------------------------------------------------------------------
    // 2. Validation & Metrics Computation Harness
    // -------------------------------------------------------------------------

    public static ValidationMetrics validateApplicationModel(ApplicationFraudScorer scorer, Dataset dataset, double threshold) {
        return evaluateModel("ApplicationFraudScorer (10-feature)", dataset, scorer::score, threshold);
    }

    public static ValidationMetrics validateKaggleModel(FraudScorer scorer, Dataset dataset, double threshold) {
        return evaluateModel("KaggleFraudScorer (29-feature)", dataset, scorer::score, threshold);
    }

    @FunctionalInterface
    public interface ScorerFunction {
        double score(double[] features);
    }

    public static ValidationMetrics evaluateModel(String modelName, Dataset dataset, ScorerFunction scorer, double threshold) {
        double[][] x = dataset.features();
        int[] y = dataset.labels();
        int n = x.length;

        double[] probs = new double[n];
        long[] latenciesNs = new long[n];

        // Inference benchmark and score collection
        for (int i = 0; i < n; i++) {
            long t0 = System.nanoTime();
            probs[i] = scorer.score(x[i]);
            latenciesNs[i] = System.nanoTime() - t0;
        }

        // Confusion Matrix
        int tp = 0, fp = 0, tn = 0, fn = 0;
        int totalFraud = 0, totalLegit = 0;

        for (int i = 0; i < n; i++) {
            boolean actualFraud = (y[i] == 1);
            boolean predFraud = (probs[i] >= threshold);

            if (actualFraud) {
                totalFraud++;
                if (predFraud) tp++; else fn++;
            } else {
                totalLegit++;
                if (predFraud) fp++; else tn++;
            }
        }

        double precision = (tp + fp > 0) ? (double) tp / (tp + fp) : 1.0;
        double recall = (tp + fn > 0) ? (double) tp / (tp + fn) : 0.0;
        double specificity = (tn + fp > 0) ? (double) tn / (tn + fp) : 0.0;
        double accuracy = (double) (tp + tn) / n;
        double f1Score = (precision + recall > 0) ? 2.0 * (precision * recall) / (precision + recall) : 0.0;
        double balancedAccuracy = (recall + specificity) / 2.0;

        // AUC-PR & AUC-ROC
        double aucPr = computeAucPr(probs, y);
        double aucRoc = computeAucRoc(probs, y);

        // Latencies in microseconds
        Arrays.sort(latenciesNs);
        double medianLatencyUs = latenciesNs[n / 2] / 1000.0;
        double p95LatencyUs = latenciesNs[(int) (n * 0.95)] / 1000.0;
        double p99LatencyUs = latenciesNs[(int) (n * 0.99)] / 1000.0;

        return new ValidationMetrics(
                modelName, n, totalFraud, totalLegit,
                tp, fp, tn, fn,
                precision, recall, specificity, accuracy, f1Score, balancedAccuracy,
                aucPr, aucRoc,
                medianLatencyUs, p95LatencyUs, p99LatencyUs
        );
    }

    public static double computeAucPr(double[] probs, int[] y) {
        int steps = 100;
        double auc = 0.0;
        double prevRecall = 1.0;

        for (int s = 0; s <= steps; s++) {
            double t = (double) s / steps;
            int tp = 0, fp = 0, fn = 0;

            for (int i = 0; i < probs.length; i++) {
                boolean pred = probs[i] >= t;
                if (y[i] == 1) {
                    if (pred) tp++; else fn++;
                } else {
                    if (pred) fp++;
                }
            }

            double prec = (tp + fp > 0) ? (double) tp / (tp + fp) : 1.0;
            double rec = (tp + fn > 0) ? (double) tp / (tp + fn) : 0.0;

            auc += prec * Math.abs(prevRecall - rec);
            prevRecall = rec;
        }

        return Math.min(1.0, Math.max(0.0, auc));
    }

    public static double computeAucRoc(double[] probs, int[] y) {
        int steps = 100;
        double auc = 0.0;
        double prevFpr = 0.0;

        for (int s = steps; s >= 0; s--) {
            double t = (double) s / steps;
            int tp = 0, fp = 0, tn = 0, fn = 0;

            for (int i = 0; i < probs.length; i++) {
                boolean pred = probs[i] >= t;
                if (y[i] == 1) {
                    if (pred) tp++; else fn++;
                } else {
                    if (pred) fp++; else tn++;
                }
            }

            double tpr = (tp + fn > 0) ? (double) tp / (tp + fn) : 0.0;
            double fpr = (tn + fp > 0) ? (double) fp / (tn + fp) : 0.0;

            auc += ((tpr + (s == steps ? 0 : 0)) / 2.0) * (fpr - prevFpr);
            prevFpr = fpr;
        }

        return Math.min(1.0, Math.max(0.0, Math.abs(auc)));
    }

    public static void saveMetricsReport(ValidationMetrics metrics, String outputPath) {
        try {
            File file = new File(outputPath);
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            try (FileWriter writer = new FileWriter(file)) {
                writer.write(metrics.toJson());
            }
            System.out.println("Saved reproducible validation metrics report to: " + file.getAbsolutePath());
        } catch (IOException e) {
            System.err.println("Warning: Could not save validation metrics report: " + e.getMessage());
        }
    }

    private static void shuffleDataset(double[][] x, int[] y, long seed) {
        List<Integer> indices = new ArrayList<>(x.length);
        for (int i = 0; i < x.length; i++) indices.add(i);
        Collections.shuffle(indices, new Random(seed));

        double[][] xCopy = new double[x.length][];
        int[] yCopy = new int[y.length];

        for (int i = 0; i < x.length; i++) {
            xCopy[i] = x[indices.get(i)];
            yCopy[i] = y[indices.get(i)];
        }

        System.arraycopy(xCopy, 0, x, 0, x.length);
        System.arraycopy(yCopy, 0, y, 0, y.length);
    }
}
