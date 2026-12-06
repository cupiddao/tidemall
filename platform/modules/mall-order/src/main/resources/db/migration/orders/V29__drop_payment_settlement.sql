-- Web3/USDT 支付与结算域移除：删除 payment/settlement 全部表
DROP SCHEMA IF EXISTS settlement CASCADE;
DROP SCHEMA IF EXISTS payment CASCADE;
