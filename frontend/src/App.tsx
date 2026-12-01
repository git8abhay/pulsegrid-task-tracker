import { Layers } from 'lucide-react';

export function App() {
  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 flex items-center justify-center p-6">
      <div className="max-w-md w-full rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="h-9 w-9 rounded-lg bg-slate-900 text-white flex items-center justify-center">
            <Layers className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-base font-semibold tracking-tight text-slate-900">
              PulseGrid
            </h1>
            <p className="text-xs text-slate-500">
              Multi-Project Delivery &amp; Workload Tracker
            </p>
          </div>
        </div>
        <div className="mt-4 pt-4 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500">
          <span>Phase 1 Foundation</span>
          <span className="font-mono text-slate-700">v0.1.0</span>
        </div>
      </div>
    </div>
  );
}

export default App;
