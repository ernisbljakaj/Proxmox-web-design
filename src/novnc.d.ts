declare module '@novnc/novnc' {
  export default class RFB extends EventTarget {
    constructor(container: HTMLElement, url: string, options?: { credentials?: { password?: string } })
    scaleViewport: boolean
    resizeSession: boolean
    viewOnly: boolean
    qualityLevel: number
    compressionLevel: number
    focus(): void
    sendKey(keysym: number, code: string, down?: boolean): void
    sendCtrlAltDel(): void
    clipboardPasteFrom(text: string): void
    disconnect(): void
  }
}
