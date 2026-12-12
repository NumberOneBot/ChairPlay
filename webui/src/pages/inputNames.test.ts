import { describe, expect, it } from 'vitest'
import { inputLook, shortDeviceName, usbId } from './inputNames'

describe('usbId', () => {
  it('reads the vendor and product from a GUID, byte-swapped', () => {
    expect(usbId('030000006d04000072c2000000000000')).toBe('046d:c272')
  })
  it('keeps a GUID it cannot read', () => {
    expect(usbId('abc')).toBe('abc')
  })
})

describe('shortDeviceName', () => {
  it('takes the word with a digit, else the last word', () => {
    expect(shortDeviceName('Logitech G HUB PRO Racing Wheel for Xbox and PC (USB)')).toBe('Wheel')
    expect(shortDeviceName('Logitech G29 Driving Force Racing Wheel')).toBe('G29')
    expect(shortDeviceName('Xbox 360 Controller')).toBe('360')
    expect(shortDeviceName('Wheel')).toBe('Wheel')
  })
})

// A mouse button shows the mouse before its name, as a pad's shows the pad (owner, 2026-12-12).
describe('inputLook', () => {
  it('gives a mouse button the mouse', () => {
    for (const name of ['Mouse Right', 'Mouse Middle', 'Mouse Back', 'Mouse Forward']) expect(inputLook(name).device).toBe('mouse')
    expect(inputLook('F5').device).toBe(null)
  })
})
