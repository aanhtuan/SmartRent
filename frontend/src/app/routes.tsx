import { roleHome } from '../shared/utils/roleHome';
import { TechniciansPage } from '../features/technicians/TechniciansPage';
import { TechnicianJobsPage } from '../features/technicians/TechnicianJobsPage';
import React from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { useAuth } from '../shared/context/AuthContext';
import { ProtectedRoute } from '../shared/components/routing/ProtectedRoute';
import { RoleGuard } from '../shared/components/routing/RoleGuard';
import { AppLayout } from '../shared/components/layout/AppLayout';

import { UtilitiesPage } from '../features/payments/UtilitiesPage';

// Features
import { LoginPage } from '../features/auth/LoginPage';
import { LandlordDashboard } from '../features/dashboard/LandlordDashboard';
import { TenantDashboard } from '../features/dashboard/TenantDashboard';
import { PropertyList } from '../features/properties/PropertyList';
import { PropertyDetail } from '../features/properties/PropertyDetail';
import { RoomList } from '../features/rooms/RoomList';
import { TenantList } from '../features/tenants/TenantList';
import { ContractList } from '../features/contracts/ContractList';
import { TenantContracts } from '../features/contracts/TenantContracts';
import { MaintenanceList } from '../features/maintenance/MaintenanceList';
import { TenantMaintenance } from '../features/maintenance/TenantMaintenance';
import { NotificationsPage } from '../features/notifications/NotificationsPage';
import { Button } from '../shared/components/ui';
import { Link } from 'react-router-dom';

const UtilityInsightsPage = React.lazy(() => import('../features/utility-insights/UtilityInsightsPage').then(m=>({default:m.UtilityInsightsPage})));
const CasePage = React.lazy(() => import('../features/coordination/CasePage').then(m=>({default:m.CasePage})));
const InvoiceLedger = React.lazy(() => import('../features/payments/InvoiceLedger').then(m => ({ default: m.InvoiceLedger })));

const RootRedirect: React.FC = () => {
  const { isAuthenticated, user } = useAuth();
  if (!isAuthenticated) return <Navigate to="/login" replace />;
  return <Navigate to={user ? roleHome[user.role] : '/login'} replace />;
};

const RentalRole: React.FC<{children: React.ReactNode}> = ({children}) => {
  const {user} = useAuth();
  return user?.role === 'TECHNICIAN' ? <Navigate to="/technician/jobs" replace /> : <>{children}</>;
};

const NotFoundPage: React.FC = () => {
  return (
    <div className="min-h-screen bg-background flex flex-col items-center justify-center p-6 text-center">
      <div className="w-16 h-16 rounded-2xl bg-surface border border-border flex items-center justify-center text-primary text-2xl font-bold mb-4 shadow-soft">
        404
      </div>
      <h1 className="text-xl text-ink">Không tìm thấy trang</h1>
      <p className="text-xs text-ink-secondary mt-1.5 max-w-sm mb-6">
        Trang bạn đang tìm kiếm không tồn tại hoặc bạn không có quyền truy cập.
      </p>
      <Link to="/">
        <Button variant="primary">Trở về trang chủ</Button>
      </Link>
    </div>
  );
};

export const AppRoutes: React.FC = () => {
  return (
    <React.Suspense fallback={<p className="p-6" role="status">Đang tải…</p>}><Routes>
      {/* Public routes */}
      <Route path="/login" element={<LoginPage />} />
      <Route path="/" element={<RootRedirect />} />

      {/* Authenticated routes */}
      <Route
        element={
          <ProtectedRoute>
            <AppLayout />
          </ProtectedRoute>
        }
      >
        <Route path="/tenant/utility-insights" element={<RoleGuard allowedRole="TENANT"><UtilityInsightsPage /></RoleGuard>} />
        <Route path="/landlord/technicians" element={<RoleGuard allowedRole="LANDLORD"><TechniciansPage /></RoleGuard>} />
        <Route path="/technician/jobs" element={<RoleGuard allowedRole="TECHNICIAN"><TechnicianJobsPage /></RoleGuard>} />
        {/* Landlord-only routes */}
        <Route path="/landlord/utilities" element={<RoleGuard allowedRole="LANDLORD"><UtilitiesPage /></RoleGuard>} />
        <Route
          path="/landlord/dashboard"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <LandlordDashboard />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/properties"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <PropertyList />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/properties/:id"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <PropertyDetail />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/rooms"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <RoomList />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/tenants"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <TenantList />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/contracts"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <ContractList />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/payments"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <Navigate to="/invoices" replace />
            </RoleGuard>
          }
        />
        <Route
          path="/landlord/maintenance"
          element={
            <RoleGuard allowedRole="LANDLORD">
              <MaintenanceList />
            </RoleGuard>
          }
        />

        {/* Tenant-only routes */}
        <Route
          path="/tenant/dashboard"
          element={
            <RoleGuard allowedRole="TENANT">
              <TenantDashboard />
            </RoleGuard>
          }
        />
        <Route
          path="/tenant/contracts"
          element={
            <RoleGuard allowedRole="TENANT">
              <TenantContracts />
            </RoleGuard>
          }
        />
        <Route
          path="/tenant/payments"
          element={
            <RoleGuard allowedRole="TENANT">
              <Navigate to="/invoices" replace />
            </RoleGuard>
          }
        />
        <Route
          path="/tenant/maintenance"
          element={
            <RoleGuard allowedRole="TENANT">
              <TenantMaintenance />
            </RoleGuard>
          }
        />

        {/* Shared Authenticated routes */}
        <Route path="/cases/:type/:id" element={<RentalRole><CasePage /></RentalRole>} />
        <Route path="/invoices" element={<RentalRole><InvoiceLedger /></RentalRole>} />
        <Route path="/notifications" element={<NotificationsPage />} />
      </Route>

      {/* Catch-all */}
      <Route path="*" element={<NotFoundPage />} />
    </Routes></React.Suspense>
  );
};
