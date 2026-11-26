package com.finxguard.backend.service;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.finxguard.backend.dao.TransactionJdbcDao;
import com.finxguard.backend.exception.InvalidTransactionException;
import com.finxguard.backend.model.Transaction;
import com.finxguard.backend.repository.TransactionRepository;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final TransactionJdbcDao transactionJdbcDao;

    public TransactionService(TransactionRepository transactionRepository, TransactionJdbcDao transactionJdbcDao) {
        this.transactionRepository = transactionRepository;
        this.transactionJdbcDao = transactionJdbcDao;
    }

    public Transaction createTransaction(Transaction transaction) {
        if (transaction == null || transaction.getAmount() == null || transaction.getAmount() <= 0) {
            throw new InvalidTransactionException("Transaction amount must be greater than 0");
        }
        return transactionRepository.save(transaction);
    }

    public Transaction createTransactionDirectJdbc(Transaction transaction) throws SQLException {
        if (transaction == null || transaction.getAmount() == null || transaction.getAmount() <= 0) {
            throw new InvalidTransactionException("Transaction amount must be greater than 0");
        }
        return transactionJdbcDao.insertTransaction(transaction);
    }

    public List<String> getUserTransactionIds(String userId) throws Exception {
        return transactionJdbcDao.findTransactionIdsByUser(userId);
    }

    public Optional<Transaction> getTransactionDirectJdbc(String transactionId) throws SQLException {
        return transactionJdbcDao.findByTransactionId(transactionId);
    }

    public List<Transaction> getUserTransactionsDirectJdbc(String userId, int limit) throws SQLException {
        return transactionJdbcDao.findByUserId(userId, limit);
    }

    public List<Transaction> getSuspiciousTransactionsDirectJdbc(int limit) throws SQLException {
        return transactionJdbcDao.findSuspicious(limit);
    }

    public Map<String, Long> getDecisionCountsDirectJdbc() throws SQLException {
        return transactionJdbcDao.countByDecision();
    }

    public int[] batchInsertDirectJdbc(List<Transaction> transactions) throws SQLException {
        return transactionJdbcDao.batchInsertTransactions(transactions);
    }
}
