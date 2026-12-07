import { useState } from 'react';
import { ApiError, api } from '../lib/api';
import type { MachineProfile, SavedProfile } from '../lib/types';

const FIELDS: [keyof MachineProfile, string, string][] = [
  ['heads', 'Heads', ''],
  ['headIntervalMm', 'Head interval', 'mm'],
  ['needles', 'Needles per head', ''],
  ['sequinNeedles', 'Sequin needles', ''],
  ['frameTravelXMm', 'Frame travel left–right', 'mm'],
  ['frameTravelYMm', 'Frame travel front–back', 'mm'],
  ['trimJumps', 'Jumps that make a trim', ''],
];

/** Add a machine profile by hand (spec: Machine profile check, entered by hand in Phase 1). */
export function ProfileDialog({ onSaved, onClose }: { onSaved: (p: SavedProfile) => void; onClose: () => void }) {
  const [p, setP] = useState<MachineProfile>({
    name: '', heads: 20, headIntervalMm: 300, needles: 9, sequinNeedles: 1,
    frameTravelXMm: 400, frameTravelYMm: 500, trimJumps: 3,
  });
  const [error, setError] = useState<string | null>(null);
  const save = async () => {
    try {
      onSaved(await api.addProfile(p));
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not save.');
    }
  };
  return (
    <div className="dialog-back" onClick={onClose}>
      <div className="dialog" role="dialog" aria-label="Add machine" onClick={(e) => e.stopPropagation()}>
        <div className="title">Add machine</div>
        <label className="form-row"><span className="label">Name</span>
          <input className="field" value={p.name} autoFocus placeholder="e.g. Machine A"
                 onChange={(e) => setP({ ...p, name: e.target.value })} />
        </label>
        <div className="grid2">
          {FIELDS.map(([k, label, unit]) => (
            <label key={k} className="form-row"><span className="label">{label}{unit && ` (${unit})`}</span>
              <input className="field" type="number" value={p[k] as number} aria-label={label}
                     onChange={(e) => setP({ ...p, [k]: Number(e.target.value) })} />
            </label>
          ))}
        </div>
        {error && <div className="err-text" role="alert">{error}</div>}
        <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
          <button className="btn" onClick={onClose}>Cancel</button>
          <button className="btn primary" onClick={save} disabled={!p.name.trim()}>Save</button>
        </div>
      </div>
    </div>
  );
}
