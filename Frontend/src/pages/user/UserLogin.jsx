import React from 'react';
import PortalLoginCard from '../../components/PortalLoginCard';

export default function UserLogin() {
  return (
    <PortalLoginCard
      role="USER"
      title="User Login"
      subtitle="Sign in to access your real-time credit card fraud protection portal."
      emailLabel="Email Address"
      emailPlaceholder="name@company.com"
      submitLabel="Sign In to User Portal"
      accentBadgeText="Customer Portal"
      showRegisterLink={true}
    />
  );
}
