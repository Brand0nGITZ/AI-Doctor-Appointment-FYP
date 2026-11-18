import { fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { QuantityInput } from './TreatmentManagementPage'

function Harness() {
  const [quantity, setQuantity] = useState(1)
  return <><QuantityInput value={quantity} onChange={setQuantity} /><output>{quantity}</output></>
}

describe('QuantityInput', () => {
  it('can be cleared and retyped without a leftover 0', () => {
    render(<Harness />)
    const box = screen.getByRole('spinbutton') as HTMLInputElement
    fireEvent.change(box, { target: { value: '' } })
    expect(box.value).toBe('')
    fireEvent.change(box, { target: { value: '20' } })
    expect(box.value).toBe('20')
    expect(screen.getByRole('status').textContent).toBe('20')
  })

  it('shows the last quantity again when left empty', () => {
    render(<Harness />)
    const box = screen.getByRole('spinbutton') as HTMLInputElement
    fireEvent.change(box, { target: { value: '' } })
    fireEvent.blur(box)
    expect(box.value).toBe('1')
  })
})
