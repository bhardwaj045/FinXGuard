import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import React from 'react';
import AdminDashboard from './AdminDashboard';
import { fetchAnalyticsSummary, fetchTransactions } from '../../services/api';
import { getRelativeDateKey } from '../../utils/dateFilters';

vi.mock('../../services/api', () => ({
  fetchAnalyticsSummary: vi.fn(),
  fetchTransactions: vi.fn(),
}));

const sampleSummary = {
  total_count: 3,
  approved_count: 1,
  review_count: 1,
  blocked_count: 1,
  fraud_rate: 33.3,
  average_risk_score: 42,
  risk_distribution: { low: 1, elevated: 1, high: 1 },
  activity_trend: [],
};

const sampleTransactions = [
  {
    id: 1,
    transactionId: 'TXN_APP_1',
    userId: 'USER_A',
    amount: 1200,
    currency: 'INR',
    riskScore: 5,
    fraudProbability: 0.05,
    decision: 'APPROVED',
    createdAt: '2026-12-03T10:00:00Z',
  },
  {
    id: 2,
    transactionId: 'TXN_REV_2',
    userId: 'USER_B',
    amount: 8500,
    currency: 'INR',
    riskScore: 45,
    fraudProbability: 0.4,
    decision: 'REVIEW',
    createdAt: '2026-12-03T10:05:00Z',
  },
  {
    id: 3,
    transactionId: 'TXN_BLK_3',
    userId: 'USER_C',
    amount: 95000,
    currency: 'INR',
    riskScore: 90,
    fraudProbability: 0.96,
    decision: 'BLOCKED',
    createdAt: '2026-12-03T10:10:00Z',
  },
];

describe('AdminDashboard interactive KPI cards and full transaction ledger', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    fetchAnalyticsSummary.mockResolvedValue(sampleSummary);
    fetchTransactions.mockResolvedValue(sampleTransactions);
  });

  afterEach(() => {
    cleanup();
  });

  it('filters transactions when clicking Approved, Under Review, Blocked, and Total Transactions KPI cards', async () => {
    render(<AdminDashboard />);

    await waitFor(() => {
      expect(screen.getAllByText('TXN_APP_1').length).toBeGreaterThan(0);
    });

    expect(screen.getAllByText('TXN_REV_2').length).toBeGreaterThan(0);
    expect(screen.getAllByText('TXN_BLK_3').length).toBeGreaterThan(0);

    // Click Approved card
    fireEvent.click(screen.getByTitle('Filter transactions: Approved'));
    expect(screen.getAllByText('TXN_APP_1').length).toBeGreaterThan(0);
    expect(screen.queryByText('TXN_REV_2')).toBeNull();
    expect(screen.queryByText('TXN_BLK_3')).toBeNull();

    // Click Under Review card
    fireEvent.click(screen.getByTitle('Filter transactions: Under Review'));
    expect(screen.getAllByText('TXN_REV_2').length).toBeGreaterThan(0);
    expect(screen.queryByText('TXN_APP_1')).toBeNull();
    expect(screen.queryByText('TXN_BLK_3')).toBeNull();

    // Click Blocked card
    fireEvent.click(screen.getByTitle('Filter transactions: Blocked'));
    expect(screen.getAllByText('TXN_BLK_3').length).toBeGreaterThan(0);
    expect(screen.queryByText('TXN_APP_1')).toBeNull();
    expect(screen.queryByText('TXN_REV_2')).toBeNull();

    // Click Total Transactions card to show all again
    fireEvent.click(screen.getByTitle('Filter transactions: Total Transactions'));
    expect(screen.getAllByText('TXN_APP_1').length).toBeGreaterThan(0);
    expect(screen.getAllByText('TXN_REV_2').length).toBeGreaterThan(0);
    expect(screen.getAllByText('TXN_BLK_3').length).toBeGreaterThan(0);
  });

  it('searches and filters transactions for Previous Day and specific calendar dates', async () => {
    const yesterdayKey = getRelativeDateKey(-1);
    const todayKey = getRelativeDateKey(0);

    fetchAnalyticsSummary.mockResolvedValue({
      ...sampleSummary,
      activity_trend: [
        { day: yesterdayKey, total_count: 1, review_count: 1, blocked_count: 0 },
        { day: todayKey, total_count: 1, review_count: 0, blocked_count: 0 },
      ],
    });
    fetchTransactions.mockResolvedValue([
      {
        id: 11,
        transactionId: 'TXN_YESTERDAY',
        userId: 'USER_PREV',
        amount: 4200,
        currency: 'INR',
        riskScore: 40,
        fraudProbability: 0.3,
        decision: 'REVIEW',
        createdAt: `${yesterdayKey}T11:30:00`,
      },
      {
        id: 12,
        transactionId: 'TXN_TODAY',
        userId: 'USER_NOW',
        amount: 1500,
        currency: 'INR',
        riskScore: 5,
        fraudProbability: 0.02,
        decision: 'APPROVED',
        createdAt: `${todayKey}T10:00:00`,
      },
      {
        id: 13,
        transactionId: 'TXN_OLDER',
        userId: 'USER_OLD',
        amount: 900,
        currency: 'INR',
        riskScore: 0,
        fraudProbability: 0.0,
        decision: 'APPROVED',
        createdAt: '2026-10-01T10:00:00',
      },
    ]);

    render(<AdminDashboard />);

    await waitFor(() => {
      expect(screen.getAllByText('TXN_YESTERDAY').length).toBeGreaterThan(0);
    });

    // Quick button: Previous Day
    fireEvent.click(screen.getByRole('button', { name: 'Previous Day' }));
    expect(screen.getAllByText('TXN_YESTERDAY').length).toBeGreaterThan(0);
    expect(screen.queryByText('TXN_TODAY')).toBeNull();
    expect(screen.queryByText('TXN_OLDER')).toBeNull();

    // Specific date input search
    fireEvent.change(screen.getByLabelText('Search transactions by specific date'), {
      target: { value: '2026-10-01' },
    });
    expect(screen.getAllByText('TXN_OLDER').length).toBeGreaterThan(0);
    expect(screen.queryByText('TXN_YESTERDAY')).toBeNull();
    expect(screen.queryByText('TXN_TODAY')).toBeNull();

    // Clicking All Dates restores everything
    fireEvent.click(screen.getByRole('button', { name: 'All Dates' }));
    expect(screen.getAllByText('TXN_YESTERDAY').length).toBeGreaterThan(0);
    expect(screen.getAllByText('TXN_TODAY').length).toBeGreaterThan(0);
    expect(screen.getAllByText('TXN_OLDER').length).toBeGreaterThan(0);
  });
});
