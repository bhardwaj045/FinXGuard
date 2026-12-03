import React from 'react';
import PortalLoginCard from '../../components/PortalLoginCard';

export default function AdminLogin() {
  return (
    <PortalLoginCard
      role="ADMIN"
      title="Administrator Login"
      subtitle="Secure console access for fraud detection and system telemetry."
      emailLabel="Admin Email Address"
      emailPlaceholder="admin@finxguard.com"
      submitLabel="Sign In to Admin Portal"
      accentBadgeText="Restricted Admin Console"
      showRegisterLink={false}
    />
  );
}
