import React, { useState, useEffect, useCallback, useRef } from 'react';
import { Search, Calendar } from 'lucide-react';
import { fetchAnalyticsSummary, fetchTransactions } from '../../services/api';
import StatusBadge from '../../components/StatusBadge';
import RiskBadge from '../../components/RiskBadge';
import LoadingState from '../../components/LoadingState';
import EmptyState from '../../components/EmptyState';
import TransactionDetailModal from '../../components/TransactionDetailModal';
import { toLocalDateKey, getRelativeDateKey, formatDisplayDate, matchesDateFilter } from '../../utils/dateFilters';

export default function AdminDashboard() {
  const [summary, setSummary] = useState(null);
  const [transactions, setTransactions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [selectedTx, setSelectedTx] = useState(null);
  const [decisionFilter, setDecisionFilter] = useState('ALL');
  const [dateFilter, setDateFilter] = useState('ALL');
  const [selectedDate, setSelectedDate] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const tableSectionRef = useRef(null);

  const loadAdminData = useCallback(async (isInitial = false) => {
    if (isInitial) setLoading(true);
    try {
      const [sumData, txsData] = await Promise.all([
        fetchAnalyticsSummary(),
        fetchTransactions()
      ]);
      setSummary(sumData);
      setTransactions(txsData);
      setError('');
    } catch (err) {
      setError(err.message);
    } finally {
      if (isInitial) setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAdminData(true);
    // Dynamic polling loop every 3 seconds
    const interval = setInterval(() => loadAdminData(false), 3000);
    return () => clearInterval(interval);
  }, [loadAdminData]);

  if (loading) {
    return <LoadingState message="Loading fraud monitoring analytics..." />;
  }
  if (error) {
    return <div role="alert" className="rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300">{error}</div>;
  }

  const totalCount = Number(summary?.total_count ?? 0);
  const approvedCount = Number(summary?.approved_count ?? 0);
  const reviewCount = Number(summary?.review_count ?? 0);
  const blockedCount = Number(summary?.blocked_count ?? 0);
  const completedCount = approvedCount + reviewCount + blockedCount;

  const avgRiskScore = summary?.average_risk_score == null
    ? 'N/A'
    : `${Math.round(Number(summary.average_risk_score))} / 100`;

  const fraudRate = summary?.fraud_rate == null
    ? 'N/A'
    : `${Number(summary.fraud_rate).toFixed(1)}%`;

  const selectDecisionFilter = (target) => {
    setDecisionFilter((prev) => (prev === target && target !== 'ALL' ? 'ALL' : target));
    if (typeof tableSectionRef.current?.scrollIntoView === 'function') {
      tableSectionRef.current.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  };

  const selectDateFilter = (preset, exactDate = '') => {
    if (exactDate) {
      setSelectedDate((prev) => (prev === exactDate ? '' : exactDate));
      setDateFilter('ALL');
    } else {
      setSelectedDate('');
      setDateFilter((prev) => (prev === preset && preset !== 'ALL' ? 'ALL' : preset));
    }
    if (typeof tableSectionRef.current?.scrollIntoView === 'function') {
      tableSectionRef.current.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  };

  const normalizedQuery = searchQuery.trim().toLowerCase();
  const filteredTransactions = transactions.filter((tx) => {
    if (decisionFilter !== 'ALL' && (tx.decision || tx.status || 'UNPROCESSED') !== decisionFilter) {
      return false;
    }
    if (!matchesDateFilter(tx, { dateFilter, selectedDate })) {
      return false;
    }
    if (normalizedQuery) {
      const idMatch = String(tx.transactionId || '').toLowerCase().includes(normalizedQuery);
      const userMatch = String(tx.userEmail || tx.userId || '').toLowerCase().includes(normalizedQuery);
      const merchantMatch = String(tx.merchantId || tx.merchantCategory || tx.merchant || '').toLowerCase().includes(normalizedQuery);
      if (!idMatch && !userMatch && !merchantMatch) {
        return false;
      }
    }
    return true;
  });
  const riskDistribution = summary?.risk_distribution || {};
  const activityTrend = Array.isArray(summary?.activity_trend) ? summary.activity_trend : [];
  const maxDailyTransactions = Math.max(
    1,
    ...activityTrend.map((day) => Number(day.total_count || 0))
  );

  const metricFilterCards = [
    {
      key: 'ALL',
      label: 'Total Transactions',
      count: totalCount,
      labelClass: 'text-slate-400',
      valueClass: 'text-white',
      hoverClass: 'hover:border-slate-600 hover:bg-slate-800/60',
      activeClass: 'border-cyan-500/60 bg-cyan-500/10 ring-1 ring-cyan-500/40',
    },
    {
      key: 'APPROVED',
      label: 'Approved',
      count: approvedCount,
      labelClass: 'text-emerald-400',
      valueClass: 'text-emerald-400',
      hoverClass: 'hover:border-emerald-500/50 hover:bg-emerald-500/5',
      activeClass: 'border-emerald-500/70 bg-emerald-500/10 ring-1 ring-emerald-500/40',
    },
    {
      key: 'REVIEW',
      label: 'Under Review',
      count: reviewCount,
      labelClass: 'text-amber-400',
      valueClass: 'text-amber-400',
      hoverClass: 'hover:border-amber-500/50 hover:bg-amber-500/5',
      activeClass: 'border-amber-500/70 bg-amber-500/10 ring-1 ring-amber-500/40',
    },
    {
      key: 'BLOCKED',
      label: 'Blocked',
      count: blockedCount,
      labelClass: 'text-red-400',
      valueClass: 'text-red-400',
      hoverClass: 'hover:border-red-500/50 hover:bg-red-500/5',
      activeClass: 'border-red-500/70 bg-red-500/10 ring-1 ring-red-500/40',
    },
  ];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-lg sm:text-xl font-bold text-white">Admin Fraud Prevention Dashboard</h1>
        <p className="text-xs text-slate-400">
          Real-time transaction stream analytics, decision distribution, and fraud case monitoring (Live Auto-Sync).
        </p>
      </div>

      {/* 6 Metric Cards Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6 gap-3">
        {metricFilterCards.map((card) => {
          const isActive = decisionFilter === card.key;
          return (
            <button
              key={card.key}
              type="button"
              onClick={() => selectDecisionFilter(card.key)}
              aria-pressed={isActive}
              title={`Filter transactions: ${card.label}`}
              className={`min-w-0 w-full text-left rounded-xl border p-3.5 space-y-1 transition-all cursor-pointer focus:outline-none focus-visible:ring-2 focus-visible:ring-emerald-400 ${
                isActive
                  ? card.activeClass
                  : `bg-slate-900 border-slate-800 ${card.hoverClass}`
              }`}
            >
              <span className={`text-[11px] font-semibold block truncate ${card.labelClass}`}>{card.label}</span>
              <div className={`text-xl font-bold font-mono ${card.valueClass}`}>{card.count}</div>
            </button>
          );
        })}

        <div className="min-w-0 bg-slate-900 border border-slate-800 rounded-xl p-3.5 space-y-1">
          <span className="text-[11px] font-semibold text-slate-400 block truncate">Fraud Rate</span>
          <div className="text-xl font-bold font-mono text-purple-400">{fraudRate}</div>
        </div>

        <div className="min-w-0 bg-slate-900 border border-slate-800 rounded-xl p-3.5 space-y-1">
          <span className="text-[11px] font-semibold text-slate-400 block truncate">Avg Risk Score</span>
          <div className="text-xl font-bold font-mono text-cyan-400">{avgRiskScore}</div>
        </div>
      </div>

      {/* Detection Reports & Status Distribution Visualizer */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-4 sm:p-5 space-y-4">
        <h2 className="text-sm font-semibold text-white">Transaction Status Distribution</h2>

        {completedCount === 0 ? (
          <div className="text-center py-6 text-slate-400 text-xs italic bg-slate-950/40 rounded-lg border border-slate-800/60">
            No processed fraud decisions yet
          </div>
        ) : (
          <div className="space-y-3">
            <div className="h-4 w-full bg-slate-950 rounded-full overflow-hidden flex border border-slate-800">
              <button
                type="button"
                onClick={() => selectDecisionFilter('APPROVED')}
                style={{ width: `${(approvedCount / completedCount) * 100}%` }}
                className="bg-emerald-500 hover:bg-emerald-400 h-full transition-all duration-500 cursor-pointer"
                title={`Approved: ${approvedCount}`}
                aria-label={`Filter Approved transactions (${approvedCount})`}
              />
              <button
                type="button"
                onClick={() => selectDecisionFilter('REVIEW')}
                style={{ width: `${(reviewCount / completedCount) * 100}%` }}
                className="bg-amber-500 hover:bg-amber-400 h-full transition-all duration-500 cursor-pointer"
                title={`Review: ${reviewCount}`}
                aria-label={`Filter Under Review transactions (${reviewCount})`}
              />
              <button
                type="button"
                onClick={() => selectDecisionFilter('BLOCKED')}
                style={{ width: `${(blockedCount / completedCount) * 100}%` }}
                className="bg-red-500 hover:bg-red-400 h-full transition-all duration-500 cursor-pointer"
                title={`Blocked: ${blockedCount}`}
                aria-label={`Filter Blocked transactions (${blockedCount})`}
              />
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 sm:gap-4 text-xs text-slate-400">
              <button
                type="button"
                onClick={() => selectDecisionFilter('APPROVED')}
                className="flex items-center gap-2 hover:text-slate-200 transition-colors cursor-pointer"
              >
                <span className="w-2.5 h-2.5 rounded-full bg-emerald-500 inline-block" />
                <span>Approved: <strong className="text-slate-200">{approvedCount}</strong> ({Math.round((approvedCount / completedCount) * 100)}%)</span>
              </button>
              <button
                type="button"
                onClick={() => selectDecisionFilter('REVIEW')}
                className="flex items-center gap-2 hover:text-slate-200 transition-colors cursor-pointer"
              >
                <span className="w-2.5 h-2.5 rounded-full bg-amber-500 inline-block" />
                <span>Review: <strong className="text-slate-200">{reviewCount}</strong> ({Math.round((reviewCount / completedCount) * 100)}%)</span>
              </button>
              <button
                type="button"
                onClick={() => selectDecisionFilter('BLOCKED')}
                className="flex items-center gap-2 hover:text-slate-200 transition-colors cursor-pointer"
              >
                <span className="w-2.5 h-2.5 rounded-full bg-red-500 inline-block" />
                <span>Blocked: <strong className="text-slate-200">{blockedCount}</strong> ({Math.round((blockedCount / completedCount) * 100)}%)</span>
              </button>
            </div>
          </div>
        )}
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <section className="space-y-4 rounded-xl border border-slate-800 bg-slate-900 p-5">
          <div>
            <h2 className="text-sm font-semibold text-white">Risk Distribution</h2>
            <p className="text-xs text-slate-400">All recorded transactions, grouped by backend risk score.</p>
          </div>
          {totalCount === 0 ? (
            <EmptyState title="No risk data available." description="Risk distribution will appear after transactions are processed." />
          ) : (
            <div className="space-y-4">
              {[
                ['Low (0–29)', Number(riskDistribution.low || 0), 'bg-emerald-500'],
                ['Elevated (30–69)', Number(riskDistribution.elevated || 0), 'bg-amber-500'],
                ['High (70–100)', Number(riskDistribution.high || 0), 'bg-red-500']
              ].map(([label, count, color]) => (
                <div key={label}>
                  <div className="mb-1.5 flex justify-between text-xs">
                    <span className="text-slate-300">{label}</span>
                    <span className="font-mono text-slate-200">{count}</span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-slate-950">
                    <div
                      className={`h-full ${color} transition-all duration-500`}
                      style={{ width: `${Math.min(100, (count / totalCount) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="space-y-4 rounded-xl border border-slate-800 bg-slate-900 p-5">
          <div>
            <h2 className="text-sm font-semibold text-white">Detection Activity</h2>
            <p className="text-xs text-slate-400">Daily transactions and REVIEW/BLOCKED decisions over the last seven days.</p>
          </div>
          {activityTrend.length === 0 ? (
            <EmptyState title="No recent activity." description="Daily activity will appear after transactions are processed." />
          ) : (
            <div className="space-y-3">
              {activityTrend.map((day) => {
                const total = Number(day.total_count || 0);
                const review = Number(day.review_count || 0);
                const blocked = Number(day.blocked_count || 0);
                const dayKey = toLocalDateKey(day.day);
                const dayLabel = formatDisplayDate(day.day);
                const isSelectedDay = Boolean(dayKey && selectedDate === dayKey);
                return (
                  <button
                    key={String(day.day)}
                    type="button"
                    onClick={() => dayKey && selectDateFilter('ALL', dayKey)}
                    title={`Filter transactions for ${dayLabel}`}
                    className={`w-full grid grid-cols-[5.5rem_1fr_3.5rem] items-center gap-3 text-xs rounded-lg px-2 py-1.5 transition-colors cursor-pointer ${
                      isSelectedDay
                        ? 'bg-emerald-500/10 ring-1 ring-emerald-500/40'
                        : 'hover:bg-slate-800/60'
                    }`}
                  >
                    <span className={`text-left ${isSelectedDay ? 'text-emerald-300 font-semibold' : 'text-slate-400'}`}>
                      {dayLabel}
                    </span>
                    <div className="flex h-2 overflow-hidden rounded-full bg-slate-950">
                      <div className="bg-amber-500" style={{ width: `${(review / maxDailyTransactions) * 100}%` }} />
                      <div className="bg-red-500" style={{ width: `${(blocked / maxDailyTransactions) * 100}%` }} />
                      <div className="bg-slate-500" style={{ width: `${(Math.max(0, total - review - blocked) / maxDailyTransactions) * 100}%` }} />
                    </div>
                    <span className="text-right font-mono text-slate-200">{total}</span>
                  </button>
                );
              })}
              <div className="flex flex-wrap gap-3 border-t border-slate-800 pt-3 text-[11px] text-slate-400">
                <span><i className="mr-1.5 inline-block h-2 w-2 rounded-full bg-amber-500" />Review</span>
                <span><i className="mr-1.5 inline-block h-2 w-2 rounded-full bg-red-500" />Blocked</span>
                <span><i className="mr-1.5 inline-block h-2 w-2 rounded-full bg-slate-500" />Other</span>
              </div>
            </div>
          )}
        </section>
      </div>

      {/* All Transactions */}
      <div ref={tableSectionRef} className="bg-slate-900 border border-slate-800 rounded-xl p-4 sm:p-5 space-y-4">
        <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-3">
          <div>
            <h2 className="text-sm font-semibold text-white">All Transactions</h2>
            <p className="text-xs text-slate-400">
              Showing {filteredTransactions.length} of {transactions.length} transaction records. Select any row to inspect ML model features and rules
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Filter transactions by decision">
            {[
              ['ALL', `All (${transactions.length})`],
              ['APPROVED', `Approved (${approvedCount})`],
              ['REVIEW', `Under Review (${reviewCount})`],
              ['BLOCKED', `Blocked (${blockedCount})`],
            ].map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => setDecisionFilter(key)}
                aria-pressed={decisionFilter === key}
                className={`px-2.5 py-1 rounded-lg text-[11px] font-semibold border transition-colors cursor-pointer ${
                  decisionFilter === key
                    ? 'bg-emerald-500/15 text-emerald-300 border-emerald-500/50'
                    : 'bg-slate-950 text-slate-400 border-slate-800 hover:text-slate-200 hover:border-slate-700'
                }`}
              >
                {label}
              </button>
            ))}
          </div>
        </div>

        {/* Search & Date / Previous Day Filter Bar */}
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-3 rounded-lg border border-slate-800 bg-slate-950/60 p-3">
          <div className="relative flex-1 min-w-0">
            <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search by Transaction ID, User, or Merchant..."
              aria-label="Search transactions"
              className="w-full rounded-lg border border-slate-800 bg-slate-900 pl-8 pr-3 py-1.5 text-xs text-slate-100 placeholder-slate-500 focus:border-emerald-500 focus:outline-none"
            />
          </div>
          <div className="flex flex-wrap items-center gap-1.5 text-[11px]">
            <button
              type="button"
              onClick={() => { setDateFilter('ALL'); setSelectedDate(''); }}
              aria-pressed={dateFilter === 'ALL' && !selectedDate}
              className={`px-2.5 py-1.5 rounded-lg font-semibold border transition-colors cursor-pointer ${
                dateFilter === 'ALL' && !selectedDate
                  ? 'bg-cyan-500/15 text-cyan-300 border-cyan-500/50'
                  : 'bg-slate-900 text-slate-400 border-slate-800 hover:text-slate-200'
              }`}
            >
              All Dates
            </button>
            <button
              type="button"
              onClick={() => { setSelectedDate(''); setDateFilter((prev) => (prev === 'TODAY' ? 'ALL' : 'TODAY')); }}
              aria-pressed={dateFilter === 'TODAY' && !selectedDate}
              className={`px-2.5 py-1.5 rounded-lg font-semibold border transition-colors cursor-pointer ${
                dateFilter === 'TODAY' && !selectedDate
                  ? 'bg-cyan-500/15 text-cyan-300 border-cyan-500/50'
                  : 'bg-slate-900 text-slate-400 border-slate-800 hover:text-slate-200'
              }`}
            >
              Today
            </button>
            <button
              type="button"
              onClick={() => { setSelectedDate(''); setDateFilter((prev) => (prev === 'YESTERDAY' ? 'ALL' : 'YESTERDAY')); }}
              aria-pressed={dateFilter === 'YESTERDAY' && !selectedDate}
              title={`Show transactions from previous day (${getRelativeDateKey(-1)})`}
              className={`px-2.5 py-1.5 rounded-lg font-semibold border transition-colors cursor-pointer ${
                dateFilter === 'YESTERDAY' && !selectedDate
                  ? 'bg-cyan-500/15 text-cyan-300 border-cyan-500/50'
                  : 'bg-slate-900 text-slate-400 border-slate-800 hover:text-slate-200'
              }`}
            >
              Previous Day
            </button>
            <label className="flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-900 px-2.5 py-1 text-slate-300">
              <Calendar className="w-3.5 h-3.5 text-slate-400" />
              <input
                type="date"
                value={selectedDate}
                onChange={(e) => { setSelectedDate(e.target.value); setDateFilter('ALL'); }}
                aria-label="Search transactions by specific date"
                className="bg-transparent text-xs text-slate-100 focus:outline-none"
              />
            </label>
            {selectedDate && (
              <button
                type="button"
                onClick={() => setSelectedDate('')}
                className="px-2 py-1.5 rounded-lg text-[11px] font-semibold border border-slate-700 bg-slate-900 text-slate-300 hover:text-white cursor-pointer"
              >
                Clear
              </button>
            )}
          </div>
        </div>

        {filteredTransactions.length === 0 ? (
          <EmptyState title="No detection data available." description="No fraud detection cases match the selected filter." />
        ) : (
          <>
            {/* Mobile Responsive Card List */}
            <div className="md:hidden max-h-[560px] overflow-y-auto space-y-2.5 pr-0.5">
              {filteredTransactions.map((tx) => (
                <button
                  key={`mobile-${tx.id || tx.transactionId}`}
                  type="button"
                  onClick={() => setSelectedTx(tx)}
                  className="w-full text-left rounded-lg border border-slate-800 bg-slate-950/70 hover:bg-slate-800/60 p-3.5 space-y-2 transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-emerald-400"
                >
                  <div className="flex items-start justify-between gap-2">
                    <span className="font-mono text-xs font-medium text-slate-100 break-all">
                      {tx.transactionId}
                    </span>
                    <StatusBadge status={tx.decision || tx.status || 'UNPROCESSED'} />
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                    <span className="text-slate-300 break-all">{tx.userId}</span>
                    <span className="font-mono font-bold text-white">
                      {tx.currency || 'INR'} {Number(tx.amount).toLocaleString()}
                    </span>
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-2 pt-1 border-t border-slate-800/70 text-[11px]">
                    <div className="flex items-center gap-2">
                      <RiskBadge score={tx.riskScore} />
                      <span className="font-mono font-semibold text-cyan-400">
                        ML: {tx.fraudProbability != null ? `${Math.round(Number(tx.fraudProbability) * 100)}%` : 'N/A'}
                      </span>
                    </div>
                    <span className="text-slate-400">
                      {tx.createdAt || tx.transactionTime
                        ? new Date(tx.createdAt || tx.transactionTime).toLocaleString()
                        : 'Unavailable'}
                    </span>
                  </div>
                </button>
              ))}
            </div>

            {/* Tablet / Desktop Scrollable Table */}
            <div className="hidden md:block max-h-[560px] overflow-auto rounded-lg border border-slate-800">
              <table className="w-full min-w-[700px] text-left text-xs text-slate-300">
                <thead className="sticky top-0 z-10 bg-slate-950 text-slate-400 uppercase text-[10px] font-semibold border-b border-slate-800">
                  <tr>
                    <th className="py-3 px-4">Transaction ID</th>
                    <th className="py-3 px-4">User</th>
                    <th className="py-3 px-4">Amount</th>
                    <th className="py-3 px-4 text-center">Risk Score</th>
                    <th className="py-3 px-4 text-center">ML Fraud Prob</th>
                    <th className="py-3 px-4 text-center">Decision</th>
                    <th className="py-3 px-4">Date / Time</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/60 bg-slate-900">
                  {filteredTransactions.map((tx) => (
                    <tr
                      key={tx.id || tx.transactionId}
                      onClick={() => setSelectedTx(tx)}
                      tabIndex={0}
                      onKeyDown={(e) => e.key === 'Enter' && setSelectedTx(tx)}
                      className="hover:bg-slate-800/60 cursor-pointer transition-colors focus:outline-none focus:bg-slate-800"
                    >
                      <td className="py-3 px-4 font-mono font-medium text-slate-100">
                        {tx.transactionId}
                      </td>
                      <td className="py-3 px-4 font-medium text-slate-200">
                        {tx.userId}
                      </td>
                      <td className="py-3 px-4 font-mono font-bold text-white">
                        {tx.currency || 'INR'} {Number(tx.amount).toLocaleString()}
                      </td>
                      <td className="py-3 px-4 text-center">
                        <RiskBadge score={tx.riskScore} />
                      </td>
                      <td className="py-3 px-4 text-center font-mono font-semibold text-cyan-400">
                        {tx.fraudProbability != null ? `${Math.round(Number(tx.fraudProbability) * 100)}%` : 'N/A'}
                      </td>
                      <td className="py-3 px-4 text-center">
                        <StatusBadge status={tx.decision || tx.status || 'UNPROCESSED'} />
                      </td>
                      <td className="py-3 px-4 text-slate-400 text-[11px]">
                        {tx.createdAt || tx.transactionTime
                          ? new Date(tx.createdAt || tx.transactionTime).toLocaleString()
                          : 'Unavailable'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </div>

      {selectedTx && (
        <TransactionDetailModal
          transaction={selectedTx}
          onClose={() => setSelectedTx(null)}
        />
      )}
    </div>
  );
}
