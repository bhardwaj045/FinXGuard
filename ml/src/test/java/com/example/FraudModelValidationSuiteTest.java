package com.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class FraudModelValidationSuiteTest {

    @BeforeAll
    static void initModels() throws Exception {
        // Ensure models are trained and bundled
        TrainApplicationModel.main(new String[0]);
    }

    @Test
    void validateApplicationModelOnIndependentDataset() throws Exception {
        ApplicationFraudScorer scorer = new ApplicationFraudScorer("model/app_fraud_model.ser");
        assertTrue(scorer.isLoaded(), "Application model should be loaded");

        // Independent evaluation dataset (seed 2026, distinct from training seed 42)
        RealisticDatasetValidator.Dataset dataset =
                RealisticDatasetValidator.generateRealisticApplicationDataset(2000, 0.05, 2026L);

        RealisticDatasetValidator.ValidationMetrics metrics =
                RealisticDatasetValidator.validateApplicationModel(scorer, dataset, 0.50);

        System.out.println("================================================================================");
        System.out.println("REPRODUCIBLE EVALUATION REPORT: ApplicationFraudScorer (10-Feature Model)");
        System.out.println("================================================================================");
        System.out.printf("Total Samples:       %d (Legit: %d, Fraud: %d)%n", metrics.totalSamples(), metrics.totalLegit(), metrics.totalFraud());
        System.out.printf("Confusion Matrix:    TP=%d, FP=%d, TN=%d, FN=%d%n", metrics.tp(), metrics.fp(), metrics.tn(), metrics.fn());
        System.out.printf("Precision:           %.4f (Target: >= 0.80)%n", metrics.precision());
        System.out.printf("Recall:              %.4f (Target: >= 0.75)%n", metrics.recall());
        System.out.printf("Specificity:         %.4f (Target: >= 0.95)%n", metrics.specificity());
        System.out.printf("F1-Score:            %.4f (Target: >= 0.75)%n", metrics.f1Score());
        System.out.printf("Accuracy:            %.4f%n", metrics.accuracy());
        System.out.printf("AUC-PR:              %.4f%n", metrics.aucPr());
        System.out.printf("AUC-ROC:             %.4f%n", metrics.aucRoc());
        System.out.printf("Latency (P50/P95/P99): %.3f µs / %.3f µs / %.3f µs (Target P99 < 50.0 µs)%n",
                metrics.medianLatencyUs(), metrics.p95LatencyUs(), metrics.p99LatencyUs());
        System.out.println("================================================================================");

        RealisticDatasetValidator.saveMetricsReport(metrics, "target/app_model_validation_metrics.json");

        assertTrue(metrics.precision() >= 0.80, "Application model Precision must meet or exceed 0.80");
        assertTrue(metrics.recall() >= 0.75, "Application model Recall must meet or exceed 0.75");
        assertTrue(metrics.specificity() >= 0.95, "Application model Specificity must meet or exceed 0.95");
        assertTrue(metrics.f1Score() >= 0.75, "Application model F1-Score must meet or exceed 0.75");
        assertTrue(metrics.p99LatencyUs() < 50.0, "Sub-microsecond / low-microsecond inference latency constraint");
    }

    @Test
    void validateKaggleModelOnIndependentDataset() throws Exception {
        FraudScorer scorer = new FraudScorer("model/fraud_model.ser");
        assertTrue(scorer.isLoaded(), "Kaggle model should be loaded");

        // Independent evaluation dataset (seed 3030, distinct from training seed 42)
        RealisticDatasetValidator.Dataset dataset =
                RealisticDatasetValidator.generateRealisticKaggleDataset(2000, 0.03, 3030L);

        RealisticDatasetValidator.ValidationMetrics metrics =
                RealisticDatasetValidator.validateKaggleModel(scorer, dataset, 0.50);

        System.out.println("================================================================================");
        System.out.println("REPRODUCIBLE EVALUATION REPORT: KaggleFraudScorer (29-Feature Model)");
        System.out.println("================================================================================");
        System.out.printf("Total Samples:       %d (Legit: %d, Fraud: %d)%n", metrics.totalSamples(), metrics.totalLegit(), metrics.totalFraud());
        System.out.printf("Confusion Matrix:    TP=%d, FP=%d, TN=%d, FN=%d%n", metrics.tp(), metrics.fp(), metrics.tn(), metrics.fn());
        System.out.printf("Precision:           %.4f (Target: >= 0.80)%n", metrics.precision());
        System.out.printf("Recall:              %.4f (Target: >= 0.75)%n", metrics.recall());
        System.out.printf("Specificity:         %.4f (Target: >= 0.95)%n", metrics.specificity());
        System.out.printf("F1-Score:            %.4f (Target: >= 0.75)%n", metrics.f1Score());
        System.out.printf("Accuracy:            %.4f%n", metrics.accuracy());
        System.out.printf("AUC-PR:              %.4f%n", metrics.aucPr());
        System.out.printf("AUC-ROC:             %.4f%n", metrics.aucRoc());
        System.out.printf("Latency (P50/P95/P99): %.3f µs / %.3f µs / %.3f µs (Target P99 < 50.0 µs)%n",
                metrics.medianLatencyUs(), metrics.p95LatencyUs(), metrics.p99LatencyUs());
        System.out.println("================================================================================");

        RealisticDatasetValidator.saveMetricsReport(metrics, "target/kaggle_model_validation_metrics.json");

        assertTrue(metrics.precision() >= 0.80, "Kaggle model Precision must meet or exceed 0.80");
        assertTrue(metrics.recall() >= 0.75, "Kaggle model Recall must meet or exceed 0.75");
        assertTrue(metrics.specificity() >= 0.95, "Kaggle model Specificity must meet or exceed 0.95");
        assertTrue(metrics.f1Score() >= 0.75, "Kaggle model F1-Score must meet or exceed 0.75");
        assertTrue(metrics.p99LatencyUs() < 50.0, "Sub-microsecond / low-microsecond inference latency constraint");
    }

    @Test
    void testMetricsReproducibilityAcrossRuns() throws Exception {
        ApplicationFraudScorer scorer = new ApplicationFraudScorer("model/app_fraud_model.ser");

        RealisticDatasetValidator.Dataset run1Dataset =
                RealisticDatasetValidator.generateRealisticApplicationDataset(1000, 0.05, 9999L);
        RealisticDatasetValidator.Dataset run2Dataset =
                RealisticDatasetValidator.generateRealisticApplicationDataset(1000, 0.05, 9999L);

        RealisticDatasetValidator.ValidationMetrics metrics1 =
                RealisticDatasetValidator.validateApplicationModel(scorer, run1Dataset, 0.50);
        RealisticDatasetValidator.ValidationMetrics metrics2 =
                RealisticDatasetValidator.validateApplicationModel(scorer, run2Dataset, 0.50);

        assertEquals(metrics1.tp(), metrics2.tp(), "True Positives must be 100% reproducible");
        assertEquals(metrics1.fp(), metrics2.fp(), "False Positives must be 100% reproducible");
        assertEquals(metrics1.tn(), metrics2.tn(), "True Negatives must be 100% reproducible");
        assertEquals(metrics1.fn(), metrics2.fn(), "False Negatives must be 100% reproducible");
        assertEquals(metrics1.precision(), metrics2.precision(), 0.000001, "Precision must be 100% deterministic");
        assertEquals(metrics1.recall(), metrics2.recall(), 0.000001, "Recall must be 100% deterministic");
        assertEquals(metrics1.f1Score(), metrics2.f1Score(), 0.000001, "F1-Score must be 100% deterministic");
    }
}
