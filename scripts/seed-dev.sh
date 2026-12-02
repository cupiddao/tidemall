#!/usr/bin/env bash
# Seed deterministic local/CI fixtures for the merchant, catalog and marketing demos.
#
# The script is idempotent: every row has either a fixed UUID or a stable business
# key and is upserted with ON CONFLICT DO UPDATE. Existing data is never deleted
# unless --reset is passed, and even then only rows owned by this script (fixed
# IDs / the seeded coupon code) are removed. No schema is dropped or truncated.
set -euo pipefail

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-tidemall}"
DB_USER="${DB_USER:-tidemall}"
DB_PASSWORD="${DB_PASSWORD:-tidemall}"

RESET=0
for arg in "$@"; do
  case "$arg" in
    --reset) RESET=1 ;;
    -h|--help)
      cat <<'USAGE'
Usage: scripts/seed-dev.sh [--reset]

Environment:
  DB_HOST (default localhost)
  DB_PORT (default 5432)
  DB_NAME (default tidemall)
  DB_USER (default tidemall)
  DB_PASSWORD (default tidemall)

--reset removes only the fixed-ID rows created by this script and then recreates
them. It never drops a schema or truncates a table.
USAGE
      exit 0
      ;;
    *)
      echo "[seed] unknown argument: $arg" >&2
      exit 2
      ;;
  esac
done

if ! command -v psql >/dev/null 2>&1; then
  echo "[seed] psql is required but was not found on PATH" >&2
  exit 1
fi

export PGPASSWORD="$DB_PASSWORD"
PSQL=(psql -X -v ON_ERROR_STOP=1 -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME")

# Fixed identifiers. Keep these in sync with web/e2e/merchant.spec.ts.
USER_ID="e2e00000-0000-4000-8000-000000000001"
MERCHANT_ID="e2e00000-0000-4000-8000-000000000002"
CATEGORY_ID="e2e00000-0000-4000-8000-000000000003"
SPU_ID="e2e00000-0000-4000-8000-000000000004"
SKU_ID="e2e00000-0000-4000-8000-000000000005"
BANNER_ID="e2e00000-0000-4000-8000-000000000006"
FLOOR_ID="e2e00000-0000-4000-8000-000000000007"
FLASH_SALE_ID="e2e00000-0000-4000-8000-000000000008"
FLASH_ITEM_ID="e2e00000-0000-4000-8000-000000000009"
COUPON_ID="e2e00000-0000-4000-8000-00000000000a"
STAFF_ID="e2e00000-0000-4000-8000-00000000000b"
E2E_WALLET="0xf39fd6e51aad88f6f4ce6ab8827279cfffb92266"

if [[ "$RESET" -eq 1 ]]; then
  echo "[seed] removing fixed-ID seed rows (--reset)"
  "${PSQL[@]}" -q <<SQL
BEGIN;
DELETE FROM marketing.coupon_claim WHERE coupon_id = '$COUPON_ID';
DELETE FROM marketing.coupon WHERE id = '$COUPON_ID' OR code = 'SEED10';
DELETE FROM marketing.flash_sale_item WHERE sale_id = '$FLASH_SALE_ID' OR id = '$FLASH_ITEM_ID';
DELETE FROM marketing.flash_sale WHERE id = '$FLASH_SALE_ID';
DELETE FROM marketing.home_floor WHERE id = '$FLOOR_ID' OR code = 'seed-hot';
DELETE FROM marketing.banner WHERE id = '$BANNER_ID';
DELETE FROM inventory.stock WHERE sku_id = '$SKU_ID';
DELETE FROM catalog.sku WHERE id = '$SKU_ID';
DELETE FROM catalog.spu WHERE id = '$SPU_ID';
DELETE FROM catalog.category WHERE id = '$CATEGORY_ID';
DELETE FROM merchant.merchant WHERE id = '$MERCHANT_ID';
DELETE FROM identity.app_user WHERE id = '$USER_ID';
COMMIT;
SQL
fi

echo "[seed] upserting fixtures into $DB_USER@$DB_HOST:$DB_PORT/$DB_NAME"
"${PSQL[@]}" -q <<SQL
BEGIN;

-- E2E login user: Anvil account #0. Only the public address is stored.
INSERT INTO identity.app_user (id, primary_wallet, nickname, status)
VALUES ('$USER_ID', '$E2E_WALLET', 'E2E 商户', 'ACTIVE')
ON CONFLICT (primary_wallet) DO UPDATE
SET nickname = COALESCE(identity.app_user.nickname, EXCLUDED.nickname),
    status = 'ACTIVE',
    updated_at = now();

INSERT INTO identity.user_role (user_id, role)
SELECT u.id, r.role
  FROM identity.app_user u
  CROSS JOIN (VALUES ('BUYER'), ('MERCHANT_OWNER'), ('MERCHANT_STAFF')) AS r(role)
 WHERE u.primary_wallet = '$E2E_WALLET'
ON CONFLICT (user_id, role) DO NOTHING;

-- 商户“声谷数码”，ACTIVE，抽佣 500 bps。
-- 一个 owner 只能有一条非 REJECTED 商户（uq_merchant_owner_live），因此已有
-- 商户会被原地更新；空库时使用固定 UUID。
INSERT INTO merchant.merchant
    (id, owner_user_id, name, slug, type, status, commission_bps, payout_address,
     contact_name, contact_phone, kyc, reviewed_at)
VALUES (
    '$MERCHANT_ID',
    (SELECT id FROM identity.app_user WHERE primary_wallet = '$E2E_WALLET'),
    '声谷数码', 'shenggu', 'COMPANY', 'ACTIVE', 500, '$E2E_WALLET',
    '声谷', '13800000000', '{"seed": true}'::jsonb, now())
ON CONFLICT (owner_user_id) WHERE status <> 'REJECTED' DO UPDATE
SET name = EXCLUDED.name,
    slug = EXCLUDED.slug,
    type = EXCLUDED.type,
    status = 'ACTIVE',
    commission_bps = EXCLUDED.commission_bps,
    payout_address = EXCLUDED.payout_address,
    contact_name = EXCLUDED.contact_name,
    contact_phone = EXCLUDED.contact_phone,
    kyc = EXCLUDED.kyc,
    reviewed_at = COALESCE(merchant.merchant.reviewed_at, EXCLUDED.reviewed_at),
    updated_at = now();

INSERT INTO merchant.merchant_staff (id, merchant_id, user_id, role, status)
SELECT '$STAFF_ID', m.id, u.id, 'OWNER', 'ACTIVE'
  FROM merchant.merchant m
  JOIN identity.app_user u ON u.id = m.owner_user_id
 WHERE u.primary_wallet = '$E2E_WALLET'
   AND m.status <> 'REJECTED'
ON CONFLICT (merchant_id, user_id) DO UPDATE
SET role = 'OWNER', status = 'ACTIVE', updated_at = now();

-- 一级类目“数码”。name 在兄弟节点内唯一，已有类目时复用而不是新插一条。
INSERT INTO catalog.category (id, parent_id, name, icon_url, sort, level, path, status)
VALUES ('$CATEGORY_ID', NULL, '数码', '/icons/icon.svg', 1, 1, '$CATEGORY_ID', 'ACTIVE')
ON CONFLICT (COALESCE(parent_id, '00000000-0000-0000-0000-000000000000'::uuid), lower(name))
DO UPDATE
SET icon_url = COALESCE(catalog.category.icon_url, EXCLUDED.icon_url),
    status = 'ACTIVE',
    path = catalog.category.id::text,
    updated_at = now();

-- SPU “Sonic 降噪耳机”，ON_SALE，归属种子商户。
INSERT INTO catalog.spu
    (id, merchant_id, category_id, title, subtitle, description, cover_url, status, attrs)
VALUES (
    '$SPU_ID',
    (SELECT m.id FROM merchant.merchant m
       JOIN identity.app_user u ON u.id = m.owner_user_id
      WHERE u.primary_wallet = '$E2E_WALLET' AND m.status <> 'REJECTED'
      ORDER BY m.created_at DESC LIMIT 1),
    (SELECT id FROM catalog.category
      WHERE parent_id IS NULL AND lower(name) = '数码' LIMIT 1),
    'Sonic 降噪耳机', '主动降噪 40dB',
    '40dB 主动降噪，单次续航 30 小时。', '/icons/icon.svg', 'ON_SALE',
    '{"seed": true, "brand": "Sonic"}'::jsonb)
ON CONFLICT (id) DO UPDATE
SET merchant_id = EXCLUDED.merchant_id,
    category_id = EXCLUDED.category_id,
    title = EXCLUDED.title,
    subtitle = EXCLUDED.subtitle,
    description = EXCLUDED.description,
    cover_url = EXCLUDED.cover_url,
    status = 'ON_SALE',
    attrs = EXCLUDED.attrs,
    updated_at = now();

-- 单一 SKU，价格单位 USDT minor（6 位小数）。
INSERT INTO catalog.sku
    (id, spu_id, sku_code, title, attrs, image_url, price_minor, original_price_minor, status)
VALUES (
    '$SKU_ID', '$SPU_ID', 'SG-SONIC-001', '黑色',
    '{"color": "黑色"}'::jsonb, '/icons/icon.svg', 129900000, 159900000, 'ACTIVE')
ON CONFLICT (spu_id, lower(sku_code)) DO UPDATE
SET title = EXCLUDED.title,
    attrs = EXCLUDED.attrs,
    image_url = EXCLUDED.image_url,
    price_minor = EXCLUDED.price_minor,
    original_price_minor = EXCLUDED.original_price_minor,
    status = 'ACTIVE',
    updated_at = now();

-- 可售库存 >= 100；已存在的种子 SKU 至少恢复到 500 件。
INSERT INTO inventory.stock (sku_id, available, reserved)
SELECT s.id, 500, 0
  FROM catalog.sku s
 WHERE s.spu_id = '$SPU_ID' AND lower(s.sku_code) = 'sg-sonic-001'
ON CONFLICT (sku_id) DO UPDATE
SET available = GREATEST(inventory.stock.available, EXCLUDED.available),
    updated_at = now();

-- 首页 Banner。
INSERT INTO marketing.banner
    (id, title, image_url, link_type, link_value, sort, status, starts_at, ends_at)
VALUES (
    '$BANNER_ID', '双十一狂欢', '/icons/icon.svg', 'SEARCH', '/search', 1, 'ACTIVE', NULL, NULL)
ON CONFLICT (id) DO UPDATE
SET title = EXCLUDED.title,
    image_url = EXCLUDED.image_url,
    link_type = EXCLUDED.link_type,
    link_value = EXCLUDED.link_value,
    sort = EXCLUDED.sort,
    status = 'ACTIVE',
    starts_at = EXCLUDED.starts_at,
    ends_at = EXCLUDED.ends_at,
    updated_at = now();

-- 首页楼层，指向种子 SPU。
INSERT INTO marketing.home_floor
    (id, code, title, subtitle, floor_type, config, sort, status)
VALUES (
    '$FLOOR_ID', 'seed-hot', '爆款推荐', '编辑精选', 'PRODUCT_GRID',
    jsonb_build_object('spuIds', jsonb_build_array('$SPU_ID'::uuid)), 1, 'ACTIVE')
ON CONFLICT (code) DO UPDATE
SET title = EXCLUDED.title,
    subtitle = EXCLUDED.subtitle,
    floor_type = EXCLUDED.floor_type,
    config = EXCLUDED.config,
    sort = EXCLUDED.sort,
    status = 'ACTIVE',
    updated_at = now();

-- 秒杀活动与秒杀商品，库存 >= 100。
INSERT INTO marketing.flash_sale (id, title, starts_at, ends_at, status)
VALUES ('$FLASH_SALE_ID', '限时秒杀', now() - interval '1 hour', now() + interval '30 days', 'ACTIVE')
ON CONFLICT (id) DO UPDATE
SET title = EXCLUDED.title,
    starts_at = EXCLUDED.starts_at,
    ends_at = EXCLUDED.ends_at,
    status = 'ACTIVE',
    updated_at = now();

INSERT INTO marketing.flash_sale_item
    (id, sale_id, spu_id, sku_id, sale_price_minor, original_price_minor, stock, sold, sort)
VALUES (
    '$FLASH_ITEM_ID', '$FLASH_SALE_ID', '$SPU_ID',
    (SELECT id FROM catalog.sku
      WHERE spu_id = '$SPU_ID' AND lower(sku_code) = 'sg-sonic-001' LIMIT 1),
    99900000, 129900000, 200, 0, 0)
ON CONFLICT (sale_id, sku_id) DO UPDATE
SET spu_id = EXCLUDED.spu_id,
    sale_price_minor = EXCLUDED.sale_price_minor,
    original_price_minor = EXCLUDED.original_price_minor,
    stock = GREATEST(marketing.flash_sale_item.stock, EXCLUDED.stock),
    sort = EXCLUDED.sort,
    updated_at = now();

-- 优惠券：满 50 减 10 USDT。
INSERT INTO marketing.coupon
    (id, code, name, type, value, min_spend_minor, max_discount_minor, total, claimed,
     per_user_limit, merchant_id, category_id, starts_at, ends_at, status)
VALUES (
    '$COUPON_ID', 'SEED10', '新客立减 10 USDT', 'FIXED', 10000000, 50000000, NULL,
    1000, 0, 1,
    (SELECT m.id FROM merchant.merchant m
       JOIN identity.app_user u ON u.id = m.owner_user_id
      WHERE u.primary_wallet = '$E2E_WALLET' AND m.status <> 'REJECTED'
      ORDER BY m.created_at DESC LIMIT 1),
    (SELECT id FROM catalog.category
      WHERE parent_id IS NULL AND lower(name) = '数码' LIMIT 1),
    now() - interval '1 hour', now() + interval '30 days', 'ACTIVE')
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name,
    type = EXCLUDED.type,
    value = EXCLUDED.value,
    min_spend_minor = EXCLUDED.min_spend_minor,
    max_discount_minor = EXCLUDED.max_discount_minor,
    total = GREATEST(marketing.coupon.total, EXCLUDED.total),
    claimed = LEAST(marketing.coupon.claimed, GREATEST(marketing.coupon.total, EXCLUDED.total)),
    per_user_limit = EXCLUDED.per_user_limit,
    merchant_id = EXCLUDED.merchant_id,
    category_id = EXCLUDED.category_id,
    starts_at = EXCLUDED.starts_at,
    ends_at = EXCLUDED.ends_at,
    status = 'ACTIVE',
    updated_at = now();

COMMIT;
SQL

echo "[seed] done. Fixture summary:"
"${PSQL[@]}" -c "
SELECT 'merchant' AS fixture, count(*) AS rows
  FROM merchant.merchant m
  JOIN identity.app_user u ON u.id = m.owner_user_id
 WHERE u.primary_wallet = '$E2E_WALLET' AND m.status <> 'REJECTED'
UNION ALL
SELECT 'spu', count(*) FROM catalog.spu WHERE title = 'Sonic 降噪耳机'
UNION ALL
SELECT 'sku_stock_ge_100', count(*)
  FROM catalog.sku s JOIN inventory.stock i ON i.sku_id = s.id
 WHERE s.spu_id = '$SPU_ID' AND i.available >= 100
UNION ALL
SELECT 'banner', count(*) FROM marketing.banner WHERE id = '$BANNER_ID'
UNION ALL
SELECT 'home_floor', count(*) FROM marketing.home_floor WHERE code = 'seed-hot'
UNION ALL
SELECT 'flash_sale_item_stock_ge_100', count(*)
  FROM marketing.flash_sale_item WHERE sale_id = '$FLASH_SALE_ID' AND stock >= 100
UNION ALL
SELECT 'coupon', count(*) FROM marketing.coupon WHERE code = 'SEED10';"
