import type { ReactNode } from 'react'
import { Link, NavLink } from 'react-router-dom'
import { useAuth } from './AuthContext'

export function DoctorLayout({ children }: { children: ReactNode }) {
  const { profile, logout } = useAuth()
  return <div className="clinic-shell doctor-shell">
    <aside className="clinic-sidebar">
      <Link className="brand dark clinic-logo" to="/doctor/dashboard"><span className="brand-mark">+</span><span>CareLink</span></Link>
      <nav className="clinic-nav" aria-label="Doctor navigation">
        <NavLink to="/doctor/dashboard" className={({ isActive }) => isActive ? 'active' : ''}><span className="nav-icon">Q</span><span>Patient queue</span></NavLink>
        <NavLink to="/doctor/consultation" className={({ isActive }) => isActive ? 'active' : ''}><span className="nav-icon">Rx</span><span>Diagnosis & prescription</span></NavLink>
        <NavLink to="/doctor/medical-records" className={({ isActive }) => isActive ? 'active' : ''}><span className="nav-icon">M</span><span>Medical prescriptions</span></NavLink>
      </nav>
      <div className="clinic-account"><span className="clinic-avatar">{profile?.accountName?.charAt(0).toUpperCase() || 'D'}</span><div><strong>{profile?.accountName || 'Doctor'}</strong><small>Doctor · {profile?.name}</small></div><button type="button" onClick={logout} aria-label="Sign out">↪</button></div>
    </aside>
    <main className="clinic-main">{children}</main>
  </div>
}
