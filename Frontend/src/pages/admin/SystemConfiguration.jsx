import React, { useState, useEffect } from 'react';
import { fetchSystemConfig, updateSystemConfig } from '../../services/api';
import { useAuth } from '../../context/AuthContext';
import { Sliders, AlertCircle, LockKeyhole, CheckCircle2, RotateCcw, Save } from 'lucide-react';

const DEFAULT_CONFIG = {
  mlFraudThreshold: 0.90,
  amountAnomalyMultiplier: 15,
  minUserHistory: 3,
  velocityThreshold: 5,
  velocityWindow: 60
};

export default function SystemConfiguration() {
  const { currentUser } = useAuth();
  const isPermitted = String(currentUser?.role || '').toUpperCase() === 'ADMIN';

  const [formData, setFormData] = useState(DEFAULT_CONFIG);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [saveError, setSaveError] = useState('');
  const [saveSuccess, setSaveSuccess] = useState('');

  useEffect(() => {
    async function loadConfig() {
      setLoading(true);
      try {
        const config = await fetchSystemConfig();
        setFormData({
          mlFraudThreshold: config.mlFraudThreshold ?? DEFAULT_CONFIG.mlFraudThreshold,
          amountAnomalyMultiplier: config.amountAnomalyMultiplier ?? DEFAULT_CONFIG.amountAnomalyMultiplier,
          minUserHistory: config.minUserHistory ?? DEFAULT_CONFIG.minUserHistory,
          velocityThreshold: config.velocityThreshold ?? DEFAULT_CONFIG.velocityThreshold,
          velocityWindow: config.velocityWindow ?? DEFAULT_CONFIG.velocityWindow,
          updatedBy: config.updatedBy || '',
          updatedAt: config.updatedAt || ''
        });
        setLoadError('');
      } catch (e) {
        setLoadError(e.message || 'Unable to load configuration.');
      } finally {
        setLoading(false);
      }
    }
    loadConfig();
  }, []);

  const handleChange = (e) => {
    if (!isPermitted) return;
    const { name, value } = e.target;
    setSaveError('');
    setSaveSuccess('');
    setFormData((prev) => ({ ...prev, [name]: value }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!isPermitted) {
      setSaveError('Not permitted: Administrator authorization is required to change thresholds.');
      return;
    }

    const payload = {
      mlFraudThreshold: Number(formData.mlFraudThreshold),
      amountAnomalyMultiplier: Number(formData.amountAnomalyMultiplier),
      minUserHistory: parseInt(formData.minUserHistory, 10),
      velocityThreshold: parseInt(formData.velocityThreshold, 10),
      velocityWindow: parseInt(formData.velocityWindow, 10),
    };

    if (!Number.isFinite(payload.mlFraudThreshold) || payload.mlFraudThreshold <= 0 || payload.mlFraudThreshold > 1) {
      setSaveError('ML Fraud Threshold must be between 0.01 and 1.00.');
      return;
    }
    if (!Number.isFinite(payload.amountAnomalyMultiplier) || payload.amountAnomalyMultiplier < 1 || payload.amountAnomalyMultiplier > 1000) {
      setSaveError('Amount Anomaly Multiplier must be between 1 and 1000.');
      return;
    }
    if (!Number.isInteger(payload.minUserHistory) || payload.minUserHistory < 1 || payload.minUserHistory > 100) {
      setSaveError('Minimum Transaction History must be between 1 and 100.');
      return;
    }
    if (!Number.isInteger(payload.velocityThreshold) || payload.velocityThreshold < 1 || payload.velocityThreshold > 1000) {
      setSaveError('Velocity Transaction Limit must be between 1 and 1000.');
      return;
    }
    if (!Number.isInteger(payload.velocityWindow) || payload.velocityWindow < 10 || payload.velocityWindow > 86400) {
      setSaveError('Velocity Time Window must be between 10 and 86400 seconds.');
      return;
    }

    setSaving(true);
    setSaveError('');
    setSaveSuccess('');
    try {
      const updated = await updateSystemConfig(payload);
      setFormData({
        mlFraudThreshold: updated.mlFraudThreshold ?? payload.mlFraudThreshold,
        amountAnomalyMultiplier: updated.amountAnomalyMultiplier ?? payload.amountAnomalyMultiplier,
        minUserHistory: updated.minUserHistory ?? payload.minUserHistory,
        velocityThreshold: updated.velocityThreshold ?? payload.velocityThreshold,
        velocityWindow: updated.velocityWindow ?? payload.velocityWindow,
        updatedBy: updated.updatedBy || currentUser?.email || '',
        updatedAt: updated.updatedAt || ''
      });
      setSaveSuccess('Configuration saved and persisted to PostgreSQL for live fraud detection.');
    } catch (err) {
      setSaveError(err.message || 'Failed to save fraud engine configuration.');
    } finally {
      setSaving(false);
    }
  };

  const handleResetDefaults = () => {
    if (!isPermitted) return;
    setSaveError('');
    setSaveSuccess('');
    setFormData((prev) => ({ ...prev, ...DEFAULT_CONFIG }));
  };

  if (loading) {
    return (
      <div className="py-12 text-center text-slate-400 text-xs">
        Loading system configuration parameters...
      </div>
    );
  }
  if (loadError) {
    return (
      <div role="alert" className="rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-sm text-red-300">
        Unable to load active fraud-engine configuration: {loadError}
      </div>
    );
  }

  return (
    <div className="max-w-3xl space-y-6">
      <div>
        <h1 className="text-xl font-bold text-white flex items-center gap-2">
          <Sliders className="w-5 h-5 text-emerald-400" />
          System Configuration
        </h1>
        <p className="text-xs text-slate-400">
          {isPermitted
            ? 'Configure live fraud-engine thresholds. Saved values are persisted in PostgreSQL and enforced by the consumer & rules services.'
            : 'Active fraud-engine thresholds. Read-only unless authenticated as an authorized Administrator.'}
        </p>
      </div>

      <form onSubmit={handleSubmit} className="bg-[#102438] border border-[#29445D] rounded-xl p-6 space-y-6">
        <div className="border-b border-[#29445D] pb-3 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
          <div>
            <h2 className="text-sm font-semibold text-white">Detection Engine Parameters</h2>
            <p className="text-xs text-slate-400">Current parameters active for the fraud engine.</p>
          </div>
          {formData.updatedBy && (
            <span className="text-[11px] text-slate-400">
              Last updated by <strong className="text-slate-200">{formData.updatedBy}</strong>
            </span>
          )}
        </div>

        {isPermitted ? (
          <div className="flex items-center gap-2 rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-200">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-400" />
            <span>Administrator permitted: edits persist to PostgreSQL and apply live to transaction scoring.</span>
          </div>
        ) : (
          <div className="flex items-center gap-2 rounded-lg border border-amber-500/30 bg-amber-500/10 px-3 py-2 text-xs text-amber-200">
            <LockKeyhole className="h-4 w-4 shrink-0 text-amber-400" />
            <span>Not permitted: Administrator authorization is required to modify system configuration.</span>
          </div>
        )}

        {saveError && (
          <div role="alert" className="flex items-center gap-2 p-3.5 rounded-lg bg-[#FF5C70]/10 border border-[#FF5C70]/30 text-[#FF5C70] text-xs font-semibold">
            <AlertCircle className="w-4 h-4 text-[#FF5C70] shrink-0" />
            <span>{saveError}</span>
          </div>
        )}

        {saveSuccess && (
          <div role="status" className="flex items-center gap-2 p-3.5 rounded-lg bg-emerald-500/10 border border-emerald-500/30 text-emerald-300 text-xs font-semibold">
            <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
            <span>{saveSuccess}</span>
          </div>
        )}

        <div className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            {/* ML Fraud Threshold */}
            <div>
              <label htmlFor="cfg-ml-thresh" className="block text-xs font-semibold text-slate-300 mb-1">
                ML Fraud Threshold
              </label>
              <input
                id="cfg-ml-thresh"
                type="number"
                step="0.01"
                min="0.01"
                max="1"
                required
                name="mlFraudThreshold"
                value={formData.mlFraudThreshold}
                onChange={handleChange}
                readOnly={!isPermitted}
                disabled={!isPermitted}
                className="w-full bg-[#0D2033] border border-[#29445D] rounded-lg px-3.5 py-2 text-xs text-[#F4F7FB] font-mono focus:outline-none focus:border-[#19C99A] disabled:opacity-65 disabled:cursor-not-allowed"
              />
              <span className="text-[11px] text-slate-500 block mt-1">
                Smile Logistic Regression probability trigger (default: 0.90)
              </span>
            </div>

            {/* Amount Anomaly Multiplier */}
            <div>
              <label htmlFor="cfg-amount-mult" className="block text-xs font-semibold text-slate-300 mb-1">
                Amount Anomaly Multiplier
              </label>
              <input
                id="cfg-amount-mult"
                type="number"
                step="0.5"
                min="1"
                max="1000"
                required
                name="amountAnomalyMultiplier"
                value={formData.amountAnomalyMultiplier}
                onChange={handleChange}
                readOnly={!isPermitted}
                disabled={!isPermitted}
                className="w-full bg-[#0D2033] border border-[#29445D] rounded-lg px-3.5 py-2 text-xs text-[#F4F7FB] font-mono focus:outline-none focus:border-[#19C99A] disabled:opacity-65 disabled:cursor-not-allowed"
              />
              <span className="text-[11px] text-slate-500 block mt-1">
                Multiplier over approved transactions baseline (default: 15×)
              </span>
            </div>

            {/* Minimum User History */}
            <div>
              <label htmlFor="cfg-min-hist" className="block text-xs font-semibold text-slate-300 mb-1">
                Minimum Transaction History
              </label>
              <input
                id="cfg-min-hist"
                type="number"
                step="1"
                min="1"
                max="100"
                required
                name="minUserHistory"
                value={formData.minUserHistory}
                onChange={handleChange}
                readOnly={!isPermitted}
                disabled={!isPermitted}
                className="w-full bg-[#0D2033] border border-[#29445D] rounded-lg px-3.5 py-2 text-xs text-[#F4F7FB] font-mono focus:outline-none focus:border-[#19C99A] disabled:opacity-65 disabled:cursor-not-allowed"
              />
              <span className="text-[11px] text-slate-500 block mt-1">
                Approved transactions required to establish baseline (default: 3)
              </span>
            </div>

            {/* Velocity Transaction Limit */}
            <div>
              <label htmlFor="cfg-vel-limit" className="block text-xs font-semibold text-slate-300 mb-1">
                Velocity Transaction Limit
              </label>
              <input
                id="cfg-vel-limit"
                type="number"
                step="1"
                min="1"
                max="1000"
                required
                name="velocityThreshold"
                value={formData.velocityThreshold}
                onChange={handleChange}
                readOnly={!isPermitted}
                disabled={!isPermitted}
                className="w-full bg-[#0D2033] border border-[#29445D] rounded-lg px-3.5 py-2 text-xs text-[#F4F7FB] font-mono focus:outline-none focus:border-[#19C99A] disabled:opacity-65 disabled:cursor-not-allowed"
              />
              <span className="text-[11px] text-slate-500 block mt-1">
                Max allowed payments within velocity time window (default: 5)
              </span>
            </div>

            {/* Velocity Time Window */}
            <div className="sm:col-span-2">
              <label htmlFor="cfg-vel-win" className="block text-xs font-semibold text-slate-300 mb-1">
                Velocity Time Window
              </label>
              <div className="flex items-center gap-2">
                <input
                  id="cfg-vel-win"
                  type="number"
                  step="1"
                  min="10"
                  max="86400"
                  required
                  name="velocityWindow"
                  value={formData.velocityWindow}
                  onChange={handleChange}
                  readOnly={!isPermitted}
                  disabled={!isPermitted}
                  className="w-full bg-[#0D2033] border border-[#29445D] rounded-lg px-3.5 py-2 text-xs text-[#F4F7FB] font-mono focus:outline-none focus:border-[#19C99A] disabled:opacity-65 disabled:cursor-not-allowed"
                />
                <span className="text-xs text-slate-400 font-medium shrink-0">seconds</span>
              </div>
              <span className="text-[11px] text-slate-500 block mt-1">
                Redis fixed sliding window duration in seconds (default: 60 seconds)
              </span>
            </div>
          </div>

          {isPermitted && (
            <div className="flex flex-wrap items-center justify-end gap-3 pt-4 border-t border-[#29445D]">
              <button
                type="button"
                onClick={handleResetDefaults}
                disabled={saving}
                className="inline-flex items-center gap-1.5 rounded-lg border border-[#29445D] bg-[#0D2033] px-3.5 py-2 text-xs font-semibold text-slate-300 hover:text-white hover:border-slate-500 transition-colors cursor-pointer disabled:opacity-50"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                Reset to Defaults
              </button>
              <button
                type="submit"
                disabled={saving}
                className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-500 hover:bg-emerald-400 px-4 py-2 text-xs font-bold text-slate-950 transition-colors cursor-pointer disabled:opacity-50"
              >
                <Save className="w-3.5 h-3.5" />
                {saving ? 'Saving...' : 'Save Configuration'}
              </button>
            </div>
          )}
        </div>
      </form>
    </div>
  );
}
