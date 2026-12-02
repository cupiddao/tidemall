/**
 * Single source of truth for buyer-app routes. `App.tsx` uses these constants
 * when declaring <Route> elements and the unit tests use them to prove that
 * every menu link in the profile page leads to a real page.
 */
export const APP_ROUTES = {
  home: "/",
  category: "/category",
  search: "/search",
  cart: "/cart",
  points: "/points",
  pointsTeam: "/points/team",
  changePassword: "/change-password",
  me: "/me",
  login: "/login",
  product: "/product/:spuId",
  checkout: "/checkout",
  coupons: "/coupons",
  invite: "/invite",
  orders: "/orders",
  orderDetail: "/orders/:orderNo",
  pay: "/pay/:orderNo",
  help: "/help",
  settings: "/settings",
  paymentPassword: "/payment-password",
  merchantApply: "/merchant-apply",
} as const;

export type AppRoutePath = (typeof APP_ROUTES)[keyof typeof APP_ROUTES];

export const APP_ROUTE_PATHS: readonly AppRoutePath[] = Object.values(APP_ROUTES);
