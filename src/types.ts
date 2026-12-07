export type VmStatus = 'running' | 'stopped'
export type ConsoleState = 'connecting' | 'connected' | 'disconnected' | 'error' | 'expired'
export interface User { id: string; name: string; username: string; role: string }
export interface VirtualMachine { id: string; name: string; os: 'windows' | 'linux' | 'other'; status: VmStatus; node: string }
export interface Session { user: User; accessToken: string }
