import { credentialError, PASSWORD_PATTERN, passwordsMatch } from './validation'

describe('clinic registration validation', () => {
  it('requires the password policy', () => {
    expect(PASSWORD_PATTERN.test('weakpass')).toBe(false)
    expect(PASSWORD_PATTERN.test('Secure123')).toBe(true)
  })
  it('rejects mismatching password confirmation', () => {
    expect(passwordsMatch('Secure123', 'Secure124')).toBe(false)
    expect(passwordsMatch('Secure123', 'Secure123')).toBe(true)
  })
  it('rejects unsupported and oversized credentials', () => {
    expect(credentialError(new File(['x'], 'file.txt', { type: 'text/plain' }))).toContain('PDF')
    const large = new File([new Uint8Array(10 * 1024 * 1024 + 1)], 'file.pdf', { type: 'application/pdf' })
    expect(credentialError(large)).toContain('10 MB')
  })
})
