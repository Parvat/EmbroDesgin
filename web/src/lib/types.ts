// Shapes of the server's JSON (server/src/main/java/com/embro/server/files/FileView.java and friends).

export type Severity = 'ERROR' | 'WARNING';
export type CheckState = 'PASSED' | 'ALERTS' | 'NOT_RUN';
export type FileResult = 'PASS' | 'REVIEW' | 'FAIL';

export interface Alert {
  check: string;
  severity: Severity;
  title: string;
  where: string;
  why: string;
  firstNumber: number;
  lastNumber: number;
  count: number;
  measured: number;
  limit: number;
  xMm: number;
  yMm: number;
}

export interface CheckStatus {
  check: string;
  state: CheckState;
  summary: string;
}

export interface Summary {
  widthMm: number;
  heightMm: number;
  stitches: number;
  colors: number;
  colorChanges: number;
  trims: number;
  jumps: number;
  sequins: number;
  averageStitchMm: number;
  longestStitchMm: number;
  satinShare: number;
  fillShare: number;
  runShare: number;
  sewingSeconds: number;
  sequinSeconds: number;
  colorStopSeconds: number;
  trimSeconds: number;
  startOffsetMm: number;
}

export interface Speeds {
  stitchesPerMinute: number;
  sequinsPerMinute: number;
  colorChangeSeconds: number;
  trimSeconds: number;
}

export interface Stop {
  index: number;
  color: string;
  name: string;
  guessed: boolean;
  sequin: boolean;
  empty: boolean;
  stitches: number;
  sequinDrops: number;
  trims: number;
}

export interface FileView {
  id: string;
  name: string;
  uploadedAt: string;
  sizeBytes: number;
  profileId: number | null;
  profileName: string | null;
  fabric: string | null;
  result: FileResult;
  errors: number;
  warnings: number;
  passed: number;
  summary: Summary;
  speeds: Speeds;
  events: number;
  stops: Stop[];
  alerts: Alert[];
  statuses: CheckStatus[];
}

export interface FileListItem {
  id: string;
  name: string;
  uploadedAt: string;
  result: FileResult;
  stitches: number;
  widthMm: number;
  heightMm: number;
  errors: number;
  warnings: number;
}

export interface MachineProfile {
  name: string;
  heads: number;
  headIntervalMm: number;
  needles: number;
  sequinNeedles: number;
  frameTravelXMm: number;
  frameTravelYMm: number;
  trimJumps: number;
}

export interface SavedProfile {
  id: number;
  profile: MachineProfile;
}
