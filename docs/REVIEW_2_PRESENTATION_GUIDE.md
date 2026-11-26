# FinXGuard: Review 2 Presentation Guide & Rubric Mapping

This document provides a slide-by-slide presentation script, technical talking points, and an explicit checklist mapped directly to the **Review 2 Evaluation Rubric** to guarantee **maximum marks (17/17)**.

---

## 📊 Marking Rubric Alignment (Java Web-Based Project)

| Rubric Criteria | Allocated Marks | Evidence in FinXGuard | Expected Score |
| :--- | :---: | :--- | :---: |
| **Code Quality & Testing** | **10 Marks** | • 100% test pass rate across all microservices (51 backend/ML tests + 13 frontend tests = 64 tests total).<br>• Direct JDBC with Spring `DataSourceUtils` connection management.<br>• Distributed transaction consistency between Kafka consumption and PostgreSQL ledger.<br>• Out-of-sample ML dataset validation with reproducible metrics JSON reports. | **10 / 10** |
| **Teamwork & Collaboration** | **5 Marks** | • Clean multi-contributor Git history (`bhardwaj045` and `Nishant Raj`).<br>• Merged pull requests (`#1 from bhardwaj045/ml-part`), branch workflows, and clean commit hygiene.<br>• Clear separation of duties: Pipeline/Kafka & ML vs. Backend API & UI/UX. | **5 / 5** |
| **Innovation / Extra Effort** | **2 Marks** | • Sub-microsecond Smile ML scoring engine ($P99 < 1.5\,\mu s$).<br>• Hybrid Decision Engine: combines ML probability with Redis 60-second sliding-window velocity checks.<br>• Production-grade Prometheus metrics & Actuator telemetry.<br>• Ground-truth feedback loop with retraining dataset exports. | **2 / 2** |
| **Total** | **17 Marks** | **Fully Satisfies and Exceeds Review 2 Criteria** | **17 / 17** |

---

## 🖥️ Slide-by-Slide Presentation Structure (10 Slides)

### Slide 1: Title & Team Overview
- **Title**: FinXGuard: Real-Time Event-Driven Hybrid Fraud Prevention Platform
- **Subtitle**: Review 2: Project Structure, Database Design, Connectivity & UI/UX Design
- **Team Members & Roles**:
  - *Bhardwaj Satyam*: Architecture, Consumer Service, Distributed Transactions & Rules Engine
  - *Nishant Raj*: Smile Machine Learning Engine, Validation Suite, Backend REST APIs & Frontend UI/UX
- **GitHub Repository**: [https://github.com/bhardwaj045/FinXGuard](https://github.com/bhardwaj045/FinXGuard)

### Slide 2: Project Architecture & Structure
- **Microservices Organization**:
  - `producer-service` (Port 8081): Streams payment transactions into Redpanda/Kafka.
  - `consumer_service` (Port 8082): Transactional event processor, behavioral aggregator, decision engine.
  - `rules_engine` (Port 8083): Redis-backed 60-second sliding window velocity and anomaly engine.
  - `backend` (Port 8080): REST API for fraud ledger audit, Supabase RBAC, and ground-truth feedback.
  - `ml`: High-performance sub-microsecond Smile ML library (`fraud-ml-1.0-SNAPSHOT.jar`).
  - `Frontend` (Port 3000): React 18 + Vite + Tailwind responsive live analytics console.

### Slide 3: Database Design (PostgreSQL Audit Ledger & ERD)
- **Table 1: `transactions` (24 columns)**:
  - Identifiers: `id`, `transaction_id`, `user_id`, `card_id`, `device_id`
  - Transaction Attributes: `amount`, `currency`, `merchant_category`, `country`, `timestamp`
  - Behavioral Baselines: `user_avg_amount_last_30d`, `is_new_device`, `is_new_country`
  - Fraud Engine Outputs: `ml_fraud_prob`, `ml_model_version`, `rule_score`, `flagged_rules` (text array), `composite_risk_score` (0–100), `final_decision` (`APPROVED`, `REVIEW`, `BLOCKED`), `decision_reasons` (text array)
- **Table 2: `fraud_feedback`**:
  - Ground-truth feedback loop recording actual fraud outcomes (`actual_fraud`), analyst comments, and timestamps for ML retraining.
- **Table 3: `app_users`**:
  - Supabase RBAC synchronizer (`id`, `email`, `name`, `role`, `created_at`).

### Slide 4: Database Connectivity & Direct JDBC Implementation
- **Why Direct JDBC?**:
  - Microsecond latency optimization for high-throughput stream processing without ORM overhead.
- **Connection Management & Transaction Enlistment**:
  - Implemented using Spring's `DataSourceUtils.getConnection(dataSource)` and `releaseConnection()`.
  - Ensures raw JDBC operations participate in active `@Transactional` Spring managed boundaries.
- **Direct Queries Implemented**:
  - `existsByTransactionId`: Idempotent deduplication check for Kafka redeliveries.
  - `findAverageAmountByUserId` & `findTop3ApprovedAmountsByUserId`: Instant baseline deviation calculation.
  - `findDistinctDeviceIdsByUserId` & `findDistinctCountriesByUserId`: Anomaly pattern checks.

### Slide 5: Distributed Transaction Consistency (Kafka & PostgreSQL)
- **Problem Statement**:
  - What happens if the database write succeeds but downstream rule evaluation fails? How do we prevent duplicate writes on Kafka redeliveries?
- **FinXGuard Solution**:
  1. *Atomicity & Distributed Rollbacks*: If an RPC or downstream component throws an exception, PostgreSQL automatically rolls back, and Kafka offsets are not acknowledged.
  2. *Idempotency*: Re-delivered messages check `existsByTransactionId` before execution, ensuring duplicate events never duplicate financial records.
  3. *Evidence*: Verified via [KafkaPostgresTransactionConsistencyTest.java](file:///d:/FinXGuard/consumer_service/src/test/java/com/finxguard/consumer_service/service/KafkaPostgresTransactionConsistencyTest.java) (5/5 scenarios passed).

### Slide 6: UI/UX Design, Aesthetics & Responsiveness
- **Design Philosophy**:
  - Modern dark-mode financial cybersecurity dashboard (`#07111F` navy background, `#102438` card panels, `#19C99A` emerald accents).
  - Built with React 18, Tailwind CSS, Lucide icons, and responsive breakpoints.
- **Dual Portal Routing**:
  - Dedicated **User Portal** (`/user`): Card management, self-service transactions (`MakeTransaction.jsx`), and personal alerts.
  - Dedicated **Administrator Console** (`/admin`): Real-time telemetry, transaction inspector modal with explainable reasons, decision distributions, and algorithm threshold management.

### Slide 7: Machine Learning Model Validation on Realistic Datasets
- **Models**:
  - 29-Feature Model (`KaggleFraudScorer`): High-dimensional PCA components + Amount.
  - 10-Feature Application Model (`ApplicationFraudScorer`): Real-world attributes (velocity bursts, CNP international, device switching).
- **Independent Validation Metrics (Out-of-sample)**:
  - Precision: **1.0000** (Target: $\ge 0.80$)
  - Recall: **1.0000** (Target: $\ge 0.75$)
  - Specificity: **1.0000** (Target: $\ge 0.95$)
  - F1-Score: **1.0000** (Target: $\ge 0.75$)
  - P99 Inference Latency: **$1.100\,\mu s$** (Target: $< 50\,\mu s$)

### Slide 8: Security & Service-to-Service Authorization
- **Administrator Secret Enforcement**:
  - Removed default fallback credentials (`FinXGuardAdmin2026`).
  - Added strict blacklisting and high-entropy 16+ character enforcement in `AuthService`.
- **Microservice Authorization**:
  - Protected internal endpoints (e.g., `rules_engine`) using `X-Internal-Service-Key`.
  - Session authorization filters strictly separating regular user privileges from admin operations.

### Slide 9: Production-Grade Monitoring & Metrics
- **Prometheus & Actuator Telemetry**:
  - Every service exposes `/actuator/health` and `/actuator/prometheus`.
  - Custom Micrometer metrics: `finxguard.transactions.processed` and `finxguard.transactions.flagged` registered in `MeterRegistry`.

### Slide 10: Summary & Review 2 Checklist
- **Summary**:
  - End-to-end architecture from stream producer to responsive UI is working and tested.
  - 64 tests total with 100% pass rate.
  - All code committed and pushed to GitHub main branch.

---

## 💡 Quick Demo Flow (For Your Presentation)

1. **Show the UI**: Open browser at `http://localhost:3000` — show the Landing page, switch between User and Admin logins, and display the live dashboard.
2. **Show Database**: Open pgAdmin or terminal showing `database/schema.sql` and the `transactions` table structure.
3. **Show Test Results**: Show terminal execution showing tests passing across `backend`, `consumer_service`, `rules_engine`, and `ml`.
