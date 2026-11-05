import type { ReactNode } from 'react'
import { Link, NavLink } from 'react-router-dom'
import { useAuth } from './AuthContext'
import { ClinicAppointmentNotifications } from './ClinicAppointmentNotifications'

const navItems = [
  { label: 'Dashboard', short: 'D', to: '/clinic/dashboard', enabled: true },
  { label: 'Appointment slots', short: 'A', to: '/clinic/slots', enabled: true },
  { label: 'Doctors', short: 'D', to: '/clinic/doctors', enabled: true },
  { label: 'Attendance check-in', short: 'QR', to: '/clinic/attendance', enabled: true },
  { label: 'Billing', short: 'RM', to: '/clinic/billing', enabled: true },
  { label: 'Clinic profile', short: 'C', to: '/clinic/profile', enabled: true },
]

export function ClinicLayout({ children }: { children: ReactNode }) {
  const { profile, logout } = useAuth()
  return <div className="clinic-shell">
    <aside className="clinic-sidebar">
      <Link className="brand dark clinic-logo" to="/clinic/dashboard"><span className="brand-mark">+</span><span>CareLink</span></Link>
      <nav className="clinic-nav" aria-label="Clinic navigation">
        {navItems.map(item => item.enabled
          ? <NavLink key={item.label} to={item.to} className={({ isActive }) => isActive ? 'active' : ''}>
              <span className="nav-icon" aria-hidden="true">{item.short}</span><span>{item.label}</span>
            </NavLink>
          : <span className="disabled" key={item.label} aria-disabled="true" title="Coming soon">
              <span className="nav-icon" aria-hidden="true">{item.short}</span><span>{item.label}</span>
            </span>)}
      </nav>
      <div className="clinic-account">
        <span className="clinic-avatar" aria-hidden="true">{profile?.name?.charAt(0).toUpperCase() || 'C'}</span>
        <div><strong>{profile?.name}</strong><small>Verified clinic</small></div>
        <button type="button" onClick={logout} aria-label="Sign out" title="Sign out">↪</button>
      </div>
    </aside>
    <main className="clinic-main">{children}</main>
    {profile?.clinicId ? <ClinicAppointmentNotifications clinicId={profile.clinicId} /> : null}
  </div>
}
