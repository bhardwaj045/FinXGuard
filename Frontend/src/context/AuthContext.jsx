import React, { createContext, useContext, useEffect, useState } from 'react';
import { supabase } from '../lib/supabaseClient';
import { backendRequest, SESSION_TOKEN_KEY } from '../services/http';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [currentUser, setCurrentUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [authError, setAuthError] = useState(null);
  const [hasLoggedOut, setHasLoggedOut] = useState(false);

  useEffect(() => {
    localStorage.removeItem('finxguard_auth_user');
    localStorage.removeItem('finxguard_registered_users');

    const clearSession = () => {
      sessionStorage.removeItem(SESSION_TOKEN_KEY);
      setCurrentUser(null);
    };

    window.addEventListener('finxguard:unauthorized', clearSession);

    // Initial session restoration
    const restoreSession = async () => {
      try {
        const storedToken = sessionStorage.getItem(SESSION_TOKEN_KEY);
        if (storedToken) {
          const profile = await backendRequest('/auth/me');
          setCurrentUser(profile);
          return;
        }

        const { data: { session }, error } = await supabase.auth.getSession();
        if (error || !session) {
          sessionStorage.removeItem(SESSION_TOKEN_KEY);
          setCurrentUser(null);
        } else {
          sessionStorage.setItem(SESSION_TOKEN_KEY, session.access_token);
          const profile = await backendRequest('/auth/me');
          setCurrentUser(profile);
        }
      } catch (err) {
        console.warn('Session restoration failed:', err);
        sessionStorage.removeItem(SESSION_TOKEN_KEY);
        setCurrentUser(null);
      } finally {
        setLoading(false);
      }
    };

    restoreSession();

    // Listen to Supabase auth events
    const { data: { subscription } } = supabase.auth.onAuthStateChange(async (event, session) => {
      if (event === 'SIGNED_OUT') {
        sessionStorage.removeItem(SESSION_TOKEN_KEY);
        setCurrentUser(null);
      } else if (session?.access_token) {
        sessionStorage.setItem(SESSION_TOKEN_KEY, session.access_token);
        if (event === 'PASSWORD_RECOVERY') {
          // Handled on /reset-password route
        }
      }
    });

    return () => {
      window.removeEventListener('finxguard:unauthorized', clearSession);
      subscription?.unsubscribe();
    };
  }, []);

  const isNetworkAuthFailure = (err) => {
    const msg = (err?.message || '').toLowerCase();
    return msg.includes('failed to fetch') || msg.includes('network') || msg.includes('fetch');
  };

  const login = async (email, password, expectedRole = null) => {
    setAuthError(null);
    const normalizedEmail = email.trim().toLowerCase();

    try {
      let profile = null;
      let usedSupabase = false;

      let supabaseResult;
      try {
        supabaseResult = await supabase.auth.signInWithPassword({
          email: normalizedEmail,
          password
        });
      } catch (networkErr) {
        if (!isNetworkAuthFailure(networkErr)) {
          throw networkErr;
        }
        supabaseResult = { error: networkErr };
      }

      if (supabaseResult?.error) {
        if (isNetworkAuthFailure(supabaseResult.error)) {
          // Fall back to direct FinXGuard backend PostgreSQL auth when Supabase host is unreachable
          const localAuth = await backendRequest('/auth/login', {
            method: 'POST',
            body: JSON.stringify({ email: normalizedEmail, password })
          });
          sessionStorage.setItem(SESSION_TOKEN_KEY, localAuth.token);
          profile = localAuth.user;
        } else {
          const msg = supabaseResult.error.message || '';
          if (msg.includes('Email not confirmed')) {
            throw new Error('Please verify your email address before signing in.');
          }
          if (msg.includes('Invalid login credentials')) {
            throw new Error('Invalid email or password.');
          }
          throw new Error(msg || 'Login failed.');
        }
      } else {
        if (!supabaseResult.data?.session?.access_token) {
          throw new Error('No active session returned. Please verify your email.');
        }

        usedSupabase = true;
        sessionStorage.setItem(SESSION_TOKEN_KEY, supabaseResult.data.session.access_token);

        // Synchronize authenticated identity to PostgreSQL profile
        profile = await backendRequest('/auth/profile/sync', {
          method: 'POST',
          body: JSON.stringify({
            name: supabaseResult.data.user?.user_metadata?.full_name || supabaseResult.data.user?.user_metadata?.name
          })
        });
      }

      // Role check based on PostgreSQL-backed profile
      if (expectedRole && profile.role !== expectedRole) {
        if (usedSupabase) {
          await supabase.auth.signOut().catch(() => {});
        } else if (sessionStorage.getItem(SESSION_TOKEN_KEY)) {
          await backendRequest('/auth/logout', { method: 'POST' }).catch(() => {});
        }
        sessionStorage.removeItem(SESSION_TOKEN_KEY);
        setCurrentUser(null);
        if (expectedRole === 'ADMIN' && profile.role === 'USER') {
          throw new Error('You do not have administrator access.');
        }
        if (expectedRole === 'USER' && profile.role === 'ADMIN') {
          throw new Error('This account belongs to the administrator portal.');
        }
        throw new Error(`This account is not authorized for the ${expectedRole.toLowerCase()} portal.`);
      }

      setCurrentUser(profile);
      setHasLoggedOut(false);
      return profile;
    } catch (error) {
      setAuthError(error.message);
      return false;
    }
  };

  const register = async ({ name, email, password, confirmPassword }) => {
    setAuthError(null);
    const normalizedEmail = email.trim().toLowerCase();
    const trimmedName = name.trim();

    if (password !== confirmPassword) {
      setAuthError('Passwords do not match.');
      return false;
    }

    if (password.length < 8) {
      setAuthError('Password must contain at least 8 characters.');
      return false;
    }

    try {
      let supabaseResult;
      try {
        supabaseResult = await supabase.auth.signUp({
          email: normalizedEmail,
          password,
          options: {
            data: {
              full_name: trimmedName,
              role: 'USER'
            }
          }
        });
      } catch (networkErr) {
        if (!isNetworkAuthFailure(networkErr)) {
          throw networkErr;
        }
        supabaseResult = { error: networkErr };
      }

      if (supabaseResult?.error) {
        if (isNetworkAuthFailure(supabaseResult.error)) {
          const localAuth = await backendRequest('/auth/register', {
            method: 'POST',
            body: JSON.stringify({ name: trimmedName, email: normalizedEmail, password })
          });
          sessionStorage.setItem(SESSION_TOKEN_KEY, localAuth.token);
          setCurrentUser(localAuth.user);
          setHasLoggedOut(false);
          return {
            user: localAuth.user,
            session: { access_token: localAuth.token },
            needsEmailVerification: false
          };
        }
        const msg = supabaseResult.error.message || '';
        if (msg.includes('already registered')) {
          throw new Error('An account with this email already exists.');
        }
        throw new Error(msg || 'Registration failed.');
      }

      const data = supabaseResult.data;

      // If an immediate session is issued (email auto-confirmation enabled)
      if (data.session) {
        sessionStorage.setItem(SESSION_TOKEN_KEY, data.session.access_token);

        const profile = await backendRequest('/auth/profile/sync', {
          method: 'POST',
          body: JSON.stringify({
            name: trimmedName
          })
        });

        setCurrentUser(profile);
        setHasLoggedOut(false);
        return { user: profile, session: data.session, needsEmailVerification: false };
      }

      // Supabase requires email verification
      return { user: data.user, session: null, needsEmailVerification: true };
    } catch (error) {
      setAuthError(error.message);
      return false;
    }
  };

  const logout = async () => {
    try {
      if (sessionStorage.getItem(SESSION_TOKEN_KEY)) {
        await backendRequest('/auth/logout', { method: 'POST' }).catch(() => {});
      }
      await supabase.auth.signOut().catch(() => {});
    } finally {
      sessionStorage.removeItem(SESSION_TOKEN_KEY);
      setCurrentUser(null);
      setHasLoggedOut(true);
    }
  };

  return (
    <AuthContext.Provider
      value={{
        currentUser,
        isAuthenticated: !!currentUser,
        loading,
        hasLoggedOut,
        role: currentUser?.role || null,
        login,
        register,
        logout,
        authError,
        setAuthError
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
