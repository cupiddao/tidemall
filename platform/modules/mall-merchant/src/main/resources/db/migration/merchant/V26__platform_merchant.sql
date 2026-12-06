-- 平台自营商户：商户控制台已下线，商品由平台后台发布，内部仍复用 merchant 维度直到第二阶段去商户化
INSERT INTO merchant.merchant
    (id, owner_user_id, name, slug, type, status, commission_bps, payout_address, contact_name)
VALUES
    ('00000000-0000-4000-8000-0000000000aa',
     '00000000-0000-4000-8000-0000000000ab',
     '平台自营', 'platform-self', 'COMPANY', 'ACTIVE', 0,
     '0x00000000000000000000000000000000000000aa', '平台运营')
ON CONFLICT (id) DO NOTHING;
