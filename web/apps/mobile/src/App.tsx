import { lazy, Suspense } from "react";
import { Outlet, Route, Routes } from "react-router-dom";
import { APP_ROUTES } from "./components/appRoutes";
import { SessionWalletSync } from "./components/SessionWalletSync";
import { TabBar } from "./components/TabBar";

const Cart = lazy(() => import("./pages/Cart"));
const Category = lazy(() => import("./pages/Category"));
const Checkout = lazy(() => import("./pages/Checkout"));
const Coupons = lazy(() => import("./pages/Coupons"));
const Help = lazy(() => import("./pages/Help"));
const Invite = lazy(() => import("./pages/Invite"));
const Login = lazy(() => import("./pages/Login"));
const MerchantApply = lazy(() => import("./pages/MerchantApply"));
const Home = lazy(() => import("./pages/Home"));
const OrderDetail = lazy(() => import("./pages/OrderDetail"));
const Orders = lazy(() => import("./pages/Orders"));
const Pay = lazy(() => import("./pages/Pay"));
const PaymentPassword = lazy(() => import("./pages/PaymentPassword"));
const Points = lazy(() => import("./pages/Points"));
const PointsTeam = lazy(() => import("./pages/PointsTeam"));
const ChangePassword = lazy(() => import("./pages/ChangePassword"));
const Product = lazy(() => import("./pages/Product"));
const Profile = lazy(() => import("./pages/Profile"));
const Search = lazy(() => import("./pages/Search"));
const Settings = lazy(() => import("./pages/Settings"));

function Layout() {
  return (
    <div className="page">
      <Outlet />
      <TabBar />
    </div>
  );
}

function PageFallback() {
  return (
    <div className="space-y-3 px-3 pt-4">
      <div className="h-36 animate-pulse rounded-2xl bg-white/70" />
      <div className="h-24 animate-pulse rounded-2xl bg-white/70" />
      <div className="grid grid-cols-2 gap-2">
        <div className="h-40 animate-pulse rounded-2xl bg-white/70" />
        <div className="h-40 animate-pulse rounded-2xl bg-white/70" />
      </div>
    </div>
  );
}

export default function App() {
  return (
    <>
      <SessionWalletSync />
      <Suspense fallback={<PageFallback />}>
        <Routes>
          <Route element={<Layout />}>
            <Route index element={<Home />} />
            <Route path={APP_ROUTES.category} element={<Category />} />
            <Route path={APP_ROUTES.search} element={<Search />} />
            <Route path={APP_ROUTES.cart} element={<Cart />} />
            <Route path={APP_ROUTES.points} element={<Points />} />
            <Route path={APP_ROUTES.me} element={<Profile />} />
          </Route>
          {/* 登录页全屏展示，不套 TabBar 布局。 */}
          <Route path={APP_ROUTES.login} element={<Login />} />
          <Route path={APP_ROUTES.product} element={<Product />} />
          <Route path={APP_ROUTES.checkout} element={<Checkout />} />
          <Route path={APP_ROUTES.coupons} element={<Coupons />} />
          <Route path={APP_ROUTES.pointsTeam} element={<PointsTeam />} />
          <Route path={APP_ROUTES.changePassword} element={<ChangePassword />} />
          <Route path={APP_ROUTES.invite} element={<Invite />} />
          <Route path={APP_ROUTES.orders} element={<Orders />} />
          <Route path={APP_ROUTES.orderDetail} element={<OrderDetail />} />
          <Route path={APP_ROUTES.pay} element={<Pay />} />
          <Route path={APP_ROUTES.help} element={<Help />} />
          <Route path={APP_ROUTES.settings} element={<Settings />} />
          <Route path={APP_ROUTES.paymentPassword} element={<PaymentPassword />} />
          <Route path={APP_ROUTES.merchantApply} element={<MerchantApply />} />
        </Routes>
      </Suspense>
    </>
  );
}
