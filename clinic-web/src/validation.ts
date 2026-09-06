export const MAX_CREDENTIAL_BYTES = 10 * 1024 * 1024
export const ALLOWED_CREDENTIAL_TYPES = ['application/pdf', 'image/jpeg', 'image/png']
export const PASSWORD_PATTERN = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{8,}$/

export function passwordsMatch(password: string, confirmation: string): boolean {
  return password === confirmation
}

export function credentialError(file?: File): string | undefined {
  if (!file) return 'Upload a clinic credential or supporting document.'
  if (!ALLOWED_CREDENTIAL_TYPES.includes(file.type)) return 'Use a PDF, JPEG, or PNG file.'
  if (file.size > MAX_CREDENTIAL_BYTES) return 'The file must be 10 MB or smaller.'
}
