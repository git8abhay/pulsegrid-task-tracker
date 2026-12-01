import { useEffect } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { RouterProvider, useRouter } from './lib/router';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { ProjectsPage } from './pages/ProjectsPage';
import { ProjectDetailPage } from './pages/ProjectDetailPage';
import { PlaceholderPage } from './pages/PlaceholderPage';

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
      <div className="min-h-screen bg-[#F8FAFC] flex items-center justify-center">
        <span className="font-mono text-xs text-slate-500">Authenticating session...</span>
      </div>
    );
  }

  if (!user) {
    return <LoginPage />;
  }

  if (pathname === '/tasks/my') {
    return (
      <PlaceholderPage
        title="My Tasks"
        subtitle="Tasks assigned to you across active projects"
        description="Task explorer and detail drawer arrive in Phase 3B."
      />
    );
  }

  if (pathname === '/tasks') {
    return (
      <PlaceholderPage
        title="All Tasks"
        subtitle="Global task search, bulk actions, and CSV export"
        description="Global task explorer arrives in Phase 3B."
      />
    );
  }

  if (pathname === '/projects') {
    return <ProjectsPage />;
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
    <RouterProvider>
      <AuthProvider>
        <AppRoutes />
      </AuthProvider>
    </RouterProvider>
  );
}

export default App;
