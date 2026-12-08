-- V31 回填 user_no 未推进序列，修正到当前最大值，避免新用户编号冲突
SELECT setval('identity.app_user_no_seq',
              GREATEST((SELECT COALESCE(MAX(user_no), 20000) FROM identity.app_user), 20000));
