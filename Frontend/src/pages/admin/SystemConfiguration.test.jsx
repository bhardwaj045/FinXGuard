import { render, screen, fireEvent, waitFor, cleanup } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import React from 'react';
import SystemConfiguration from './SystemConfiguration';
import { fetchSystemConfig, updateSystemConfig } from '../../services/api';
import { useAuth } from '../../context/AuthContext';

vi.mock('../../services/api', () => ({
  fetchSystemConfig: vi.fn(),
  updateSystemConfig: vi.fn(),
}));

vi.mock('../../context/AuthContext', () => ({
  useAuth: vi.fn(),
}));

describe('SystemConfiguration permission and persistence', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    fetchSystemConfig.mockResolvedValue({
      mlFraudThreshold: 0.9,
      amountAnomalyMultiplier: 15,
      minUserHistory: 3,
      velocityThreshold: 5,
      velocityWindow: 60,
      updatedBy: 'system',
    });
  });

  afterEach(() => {
    cleanup();
  });

  it('blocks editing when user is not permitted (non-ADMIN role)', async () => {
    useAuth.mockReturnValue({
      currentUser: { id: 'u1', email: 'user@example.com', role: 'USER' },
    });

    render(<SystemConfiguration />);

    await waitFor(() => {
      expect(screen.getByText(/Not permitted: Administrator authorization is required/i)).toBeTruthy();
    });

    const mlInput = screen.getByLabelText('ML Fraud Threshold');
    expect(mlInput.disabled).toBe(true);
    expect(screen.queryByRole('button', { name: /Save Configuration/i })).toBeNull();
    expect(updateSystemConfig).not.toHaveBeenCalled();
  });

  it('allows ADMIN to edit and save persisted configuration values', async () => {
    useAuth.mockReturnValue({
      currentUser: { id: 'a1', email: 'admin@finxguard.com', role: 'ADMIN' },
    });
    updateSystemConfig.mockResolvedValue({
      mlFraudThreshold: 0.85,
      amountAnomalyMultiplier: 12,
      minUserHistory: 4,
      velocityThreshold: 7,
      velocityWindow: 90,
      updatedBy: 'admin@finxguard.com',
    });

    render(<SystemConfiguration />);

    await waitFor(() => {
      expect(screen.getByText(/Administrator permitted:/i)).toBeTruthy();
    });

    const mlInput = screen.getByLabelText('ML Fraud Threshold');
    expect(mlInput.disabled).toBe(false);

    fireEvent.change(mlInput, { target: { value: '0.85' } });
    fireEvent.change(screen.getByLabelText('Velocity Transaction Limit'), { target: { value: '7' } });

    fireEvent.click(screen.getByRole('button', { name: /Save Configuration/i }));

    await waitFor(() => {
      expect(updateSystemConfig).toHaveBeenCalledWith({
        mlFraudThreshold: 0.85,
        amountAnomalyMultiplier: 15,
        minUserHistory: 3,
        velocityThreshold: 7,
        velocityWindow: 60,
      });
    });

    expect(screen.getByRole('status').textContent).toContain('Configuration saved and persisted');
  });
});
