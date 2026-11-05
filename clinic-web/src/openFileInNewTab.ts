/**
 * Opens a fetched file in a new tab and reports whether the browser allowed it.
 * `noopener` cannot be passed to window.open here: it makes the call return null
 * even on success, which looks the same as a blocked pop-up.
 */
export function openFileInNewTab(file: Blob) {
  const url = URL.createObjectURL(file)
  const opened = window.open(url, '_blank')
  if (opened) opened.opener = null
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
  return Boolean(opened)
}
