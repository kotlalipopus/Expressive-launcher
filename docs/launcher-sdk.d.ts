// Типы Expressive Launcher Plugin SDK 3. Подключайте в редакторе: /// <reference path="launcher-sdk.d.ts" />
type Permission = 'system' | 'apps' | 'launch' | 'torch' | 'audio' | 'clipboard';

interface ThemeInfo {
  dark: boolean; accent: string;
  colors: Record<'primary' | 'onPrimary' | 'primaryContainer' | 'onPrimaryContainer' | 'secondary' | 'tertiary' | 'surface' | 'onSurface' | 'surfaceVariant' | 'onSurfaceVariant' | 'surfaceContainer' | 'surfaceContainerHigh' | 'outline' | 'error', string>;
  shapes: { small: number; medium: number; large: number; extraLarge: number };
  motion: { stiffness: number; damping: number };
}
interface SystemInfo {
  battery: { level: number; charging: boolean; temperature: number };
  memory: { used: number; total: number; percent: number };
  storage: { used: number; total: number; percent: number };
  network: 'wifi' | 'cellular' | 'ethernet' | 'offline';
  theme: { dark: boolean };
}
interface EnvInfo {
  sdkVersion: number; android: number; tablet: boolean; landscape: boolean; widthDp: number; heightDp: number;
  density: number; refreshRate: number; powerSave: boolean; motion: 'full' | 'reduced' | 'minimal'; locale: string; dark: boolean;
}
interface LauncherApi {
  readonly version: number;
  has(p: Permission): boolean;
  request(p: Permission): boolean;
  storage: {
    get(key: string, fallback?: string): string | null; set(key: string, value: string): boolean; remove(key: string): void;
    keys(): string[]; getJSON<T>(key: string, fallback?: T): T; setJSON(key: string, value: unknown): boolean;
  };
  haptic(kind?: 'tick' | 'click' | 'heavy' | 'success'): void;
  toast(text: string): void;
  launchApp(pkg: string): boolean;
  torch(on: boolean): boolean;
  system(): SystemInfo | null;
  clipboard: { write(text: string): boolean };
  audio: { volume(): number; setVolume(fraction: number): boolean };
  apps: { list(): { pkg: string; label: string }[]; icon(pkg: string, size?: number): string | null };
  env(): EnvInfo;
  theme(): ThemeInfo;
  events: { emit(topic: string, data?: unknown): boolean; on(topic: string, fn: (data: any, topic: string) => void): () => void; off(topic: string, fn: Function): void };
  ui: {
    window(o: { title?: string; html: string; width?: number; height?: number; dock?: 'float' | 'left' | 'right' | 'bottom' }): string;
    closeWindow(id: string): void; post(id: string, data: unknown): void;
    onMessage(fn: (id: string, data: any) => void): void;
    menu(items: { id: string; label: string }[], x?: number, y?: number): Promise<string | null>;
    dialog(o: { title?: string; message?: string; buttons?: string[] }): Promise<number | null>;
  };
  lifecycle: { on(fn: (state: 'resume' | 'pause') => void): void };
  onPermission(fn: (e: { permission: Permission; granted: boolean }) => void): void;
}
interface HTMLCanvasElement { launcher: LauncherApi; settings: Record<string, any>; launcherTheme: ThemeInfo; launcherState?: SystemInfo }
declare const canvas: HTMLCanvasElement;
