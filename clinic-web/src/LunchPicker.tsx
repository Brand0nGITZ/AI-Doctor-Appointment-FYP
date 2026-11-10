import { defaultLunch, lunchEndOptions, lunchStartOptions } from './scheduleHours'

export interface LunchValue { lunch: boolean; lunchStart: string; lunchEnd: string }

/** Keeps the current value visible even when it no longer fits, so staff can see what to change. */
function withCurrent(options: string[], current: string) {
  return options.includes(current) ? options : [current, ...options].sort()
}

/**
 * A lunch break switch with start and end pickers that only offer valid times:
 * inside the opening hours, on the hour or half hour, 30 minutes to 2 hours long.
 */
export function LunchPicker({ label, start, end, value, onChange }: {
  label: string; start: string; end: string; value: LunchValue; onChange: (value: LunchValue) => void
}) {
  const fallback = defaultLunch(start, end)
  const starts = lunchStartOptions(start, end)
  const ends = lunchEndOptions(value.lunchStart, end)
  const possible = Boolean(fallback)

  function toggle(on: boolean) {
    if (!on) { onChange({ ...value, lunch: false }); return }
    const fits = starts.includes(value.lunchStart) && ends.includes(value.lunchEnd)
    onChange(fits || !fallback ? { ...value, lunch: true } : { lunch: true, ...fallback })
  }

  function changeStart(lunchStart: string) {
    const validEnds = lunchEndOptions(lunchStart, end)
    const oneHour = validEnds.find(time => time > lunchStart && validEnds.indexOf(time) === 1) || validEnds[0] || value.lunchEnd
    onChange({ ...value, lunchStart, lunchEnd: validEnds.includes(value.lunchEnd) ? value.lunchEnd : oneHour })
  }

  return <div className={`lunch-picker ${value.lunch ? '' : 'off'}`}>
    <label className="day-switch" title={possible ? undefined : 'Opening hours are too short for a lunch break.'}>
      <input type="checkbox" checked={value.lunch} disabled={!possible && !value.lunch} onChange={event => toggle(event.target.checked)} />
      <span>Lunch break</span>
    </label>
    {value.lunch ? <span className="lunch-picker-times">
      <select aria-label={`${label} lunch start`} value={value.lunchStart} onChange={event => changeStart(event.target.value)}>
        {withCurrent(starts, value.lunchStart).map(time => <option key={time} value={time} disabled={!starts.includes(time)}>{time}</option>)}
      </select>
      <span>to</span>
      <select aria-label={`${label} lunch end`} value={value.lunchEnd} onChange={event => onChange({ ...value, lunchEnd: event.target.value })}>
        {withCurrent(ends, value.lunchEnd).map(time => <option key={time} value={time} disabled={!ends.includes(time)}>{time}</option>)}
      </select>
    </span> : <small>{possible ? 'None' : 'Too short for lunch'}</small>}
  </div>
}
