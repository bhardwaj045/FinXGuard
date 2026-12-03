import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import UserDashboard from './UserDashboard';
import { fetchTransactions, fetchUserAlerts } from '../../services/api';
import { useAuth } from '../../context/AuthContext';

vi.mock('../../services/api', () => ({
  fetchTransactions: vi.fn(),
  fetchUserAlerts: vi.fn(),
}));

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

describe('UserDashboard interactive KPI cards and responsive layout', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuth.mockReturnValue({
      currentUser: { id: 'u1', name: 'Test User', email: 'user@example.com', role: 'USER' },
    });
    fetchUserAlerts.mockResolvedValue([]);
    fetchTransactions.mockResolvedValue([
      {
        id: 1,
        transactionId: 'UTXN_APP_1',
        merchant: 'Retail Store',
        amount: 1000,
        currency: 'INR',
        riskScore: 4,
        fraudProbability: 0.04,
        decision: 'APPROVED',
      },
      {
        id: 2,
        transactionId: 'UTXN_REV_2',
        merchant: 'Electronics Hub',
        amount: 28000,
        currency: 'INR',
        riskScore: 42,
        fraudProbability: 0.56,
        decision: 'REVIEW',
      },
      {
        id: 3,
        transactionId: 'UTXN_BLK_3',
        merchant: 'Wire Portal',
        amount: 95000,
        currency: 'INR',
        riskScore: 88,
        fraudProbability: 0.96,
        decision: 'BLOCKED',
      },
    ]);
  });

  afterEach(() => {
    cleanup();
  });

  it('filters transactions when clicking Approved, Under Review, Blocked, and Total Transactions cards', async () => {
    render(
      <MemoryRouter>
        <UserDashboard />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getAllByText('UTXN_APP_1').length).toBeGreaterThan(0);
    });

    fireEvent.click(screen.getByTitle('Filter transactions: Approved'));
    expect(screen.getAllByText('UTXN_APP_1').length).toBeGreaterThan(0);
    expect(screen.queryByText('UTXN_REV_2')).toBeNull();
    expect(screen.queryByText('UTXN_BLK_3')).toBeNull();

    fireEvent.click(screen.getByTitle('Filter transactions: Under Review'));
    expect(screen.getAllByText('UTXN_REV_2').length).toBeGreaterThan(0);
    expect(screen.queryByText('UTXN_APP_1')).toBeNull();

    fireEvent.click(screen.getByTitle('Filter transactions: Blocked'));
    expect(screen.getAllByText('UTXN_BLK_3').length).toBeGreaterThan(0);
    expect(screen.queryByText('UTXN_APP_1')).toBeNull();

    fireEvent.click(screen.getByTitle('Filter transactions: Total Transactions'));
    expect(screen.getAllByText('UTXN_APP_1').length).toBeGreaterThan(0);
    expect(screen.getAllByText('UTXN_REV_2').length).toBeGreaterThan(0);
    expect(screen.getAllByText('UTXN_BLK_3').length).toBeGreaterThan(0);
  });
});
