import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { openFileInNewTab } from './openFileInNewTab'

describe('openFileInNewTab', () => {
  const file = new Blob(['report'], { type: 'application/pdf' })

  beforeEach(() => {
    vi.useFakeTimers()
    URL.createObjectURL = vi.fn(() => 'blob:report')
    URL.revokeObjectURL = vi.fn()
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
  })

  it('reports success without using a feature that hides the result, and detaches the new tab', () => {
    const tab = { opener: window } as unknown as Window
    const open = vi.spyOn(window, 'open').mockReturnValue(tab)

    expect(openFileInNewTab(file)).toBe(true)
    expect(open).toHaveBeenCalledWith('blob:report', '_blank')
    expect(tab.opener).toBeNull()
  })

  it('reports a blocked pop-up', () => {
    vi.spyOn(window, 'open').mockReturnValue(null)

    expect(openFileInNewTab(file)).toBe(false)
  })

  it('releases the file only after the new tab has had time to load it', () => {
    vi.spyOn(window, 'open').mockReturnValue(null)

    openFileInNewTab(file)
    expect(URL.revokeObjectURL).not.toHaveBeenCalled()
    vi.advanceTimersByTime(60_000)
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:report')
  })
})
