'use strict';

let session = null;
const element = (id) => document.getElementById(id);
const message = (text) => { element('message').textContent = text; };

async function request(path, method = 'GET', body, retry = true) {
  const response = await fetch(`/api/v1/auth${path}`, {
    method, headers: { 'Content-Type': 'application/json', ...(session ? { Authorization: `Bearer ${session.accessToken}` } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (response.status === 401 && session && retry && path !== '/refresh') {
    try {
      session = await request('/refresh', 'POST', { refreshToken: session.refreshToken, accountType: 'CLINIC' }, false);
      return await request(path, method, body, false);
    } catch (error) {
      session = null;
      render();
      throw error;
    }
  }
  if (response.status === 204) return null;
  const data = await response.json();
  if (!response.ok) throw new Error(data.message || 'Request failed. Please try again.');
  return data;
}

function render() {
  element('auth-panel').hidden = !!session;
  element('profile-panel').hidden = !session;
  if (!session) return;
  const user = session.user;
  const clinic = user.clinic;
  element('clinic-name').textContent = clinic.name;
  element('verification').textContent = `Verification: ${clinic.verification_status}. ${clinic.verification_status === 'APPROVED' ? 'Clinic approved.' : 'Operational access is not approved.'}`;
  element('clinic-details').textContent = `${clinic.address} | ${clinic.specialization} | Registration: ${clinic.registration_number}`;
  element('account-email').textContent = user.email;
  element('profile-form').elements.fullName.value = user.fullName;
  element('profile-form').elements.phone.value = user.phone;
  element('clinic-form').elements.operatingHours.value = clinic.operating_hours;
}

async function run(action) {
  document.querySelectorAll('button').forEach((button) => { button.disabled = true; });
  message('');
  try { await action(); } catch (error) { message(error.message || 'Cannot reach the backend.'); }
  finally { document.querySelectorAll('button').forEach((button) => { button.disabled = false; }); }
}

function formData(form) {
  return Object.fromEntries(Array.from(new FormData(form), ([key, value]) => [key, key === 'password' || key === 'confirmation' ? value : value.trim()]));
}

element('show-login').onclick = () => { element('login-form').hidden = false; element('register-form').hidden = true; message(''); };
element('show-register').onclick = () => { element('login-form').hidden = true; element('register-form').hidden = false; message(''); };
element('login-form').onsubmit = (event) => {
  event.preventDefault();
  run(async () => {
    session = await request('/login', 'POST', { ...formData(event.target), accountType: 'CLINIC' });
    event.target.reset();
    render();
    message('Profile loaded from the database.');
  });
};
element('register-form').onsubmit = (event) => {
  event.preventDefault();
  run(async () => {
    const details = formData(event.target);
    if (details.password !== details.confirmation) throw new Error('Passwords do not match.');
    delete details.confirmation;
    const result = await request('/register', 'POST', { ...details, accountType: 'CLINIC' });
    event.target.reset();
    element('show-login').onclick();
    message(result.message);
  });
};
element('profile-form').onsubmit = (event) => {
  event.preventDefault();
  run(async () => { session.user = await request('/me', 'PATCH', formData(event.target)); render(); message('Contact details saved to database.'); });
};
element('clinic-form').onsubmit = (event) => {
  event.preventDefault();
  run(async () => { session.user = await request('/clinic', 'PATCH', formData(event.target)); render(); message('Operating hours saved to database.'); });
};
element('reload').onclick = () => run(async () => { session.user = await request('/me'); render(); message('Latest database values loaded.'); });
element('logout').onclick = () => run(async () => {
  try { await request('/logout', 'POST'); }
  finally { session = null; render(); }
});

if (location.hash) history.replaceState(null, '', location.pathname);
render();
