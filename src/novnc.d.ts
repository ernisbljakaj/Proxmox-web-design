declare module '@novnc/novnc' {
  export default class RFB {
    constructor(container: HTMLElement, url: string, options?: { credentials?: { password?: string } })
    scaleViewport: boolean
    resizeSession: boolean
    addEventListener(event: 'connect' | 'disconnect' | 'securityfailure', listener: () => void): void
    disconnect(): void
  }
}
