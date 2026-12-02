import { useEffect } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ThemeProvider } from './context/ThemeContext';
import { RouterProvider, useRouter } from './lib/router';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { AllTasksPage } from './pages/AllTasksPage';
import { MyTasksPage } from './pages/MyTasksPage';
import { ProjectsPage } from './pages/ProjectsPage';
import { ProjectDetailPage } from './pages/ProjectDetailPage';
import { TeamPage } from './pages/TeamPage';

function AppRoutes() {
  const { user, loading } = useAuth();
  const { pathname, navigate } = useRouter();

  useEffect(() => {
    if (loading) {
      return;
    }
    if (!user && pathname !== '/login') {
      navigate('/login', { replace: true });
      return;
    }
    if (user && (pathname === '/' || pathname === '/login')) {
      navigate('/dashboard', { replace: true });
    }
  }, [user, loading, pathname, navigate]);

  if (loading) {
    return (
      <div className="min-h-screen bg-canvas text-ink flex items-center justify-center p-4">
        <div className="flex items-center gap-2.5 rounded-xl border border-line bg-surface px-4 py-3 shadow-card">
          <span className="h-2 w-2 rounded-full bg-accent animate-pulse" />
          <span className="font-mono text-xs text-ink-secondary">Authenticating session...</span>
        </div>
      </div>
    );
  }

  if (!user) {
    return <LoginPage />;
  }

  if (pathname === '/tasks/my' || pathname === '/my-tasks') {
    return <MyTasksPage />;
  }

  if (pathname === '/tasks') {
    return <AllTasksPage />;
  }

  if (pathname === '/projects') {
    return <ProjectsPage />;
  }

  if (pathname === '/team') {
    return <TeamPage />;
  }

  if (pathname.startsWith('/projects/')) {
    const projectId = pathname.slice('/projects/'.length).split('/')[0];
    if (projectId) {
      return <ProjectDetailPage projectId={projectId} />;
    }
    return <ProjectsPage />;
  }

  return <DashboardPage />;
}

export function App() {
  return (
    <ThemeProvider>
      <RouterProvider>
        <AuthProvider>
          <AppRoutes />
        </AuthProvider>
      </RouterProvider>
    </ThemeProvider>
  );
}

export default App;
