-- =====================================================================================
-- NodeSecure - DEMO DATA for the organization of user `fperez` (SafeZone Demo)
-- =====================================================================================
-- Target  : the FreeDB database (MySQL 8.0) administered with phpMyAdmin.
-- Order   : import AFTER multitenant_rbac.sql and saas_traceability_reporting.sql.
-- Safety  : ADDITIVE ONLY. Existing rows are never updated or deleted; no table is altered.
--           No ids are hard-coded: every row is linked by natural keys (username, warehouse
--           name, zone code, MAC address, SKU) and protected with NOT EXISTS, so importing the
--           file twice does not duplicate anything.
-- Plan    : the organization keeps its subscription limits. No warehouse is added and new
--           sensors are inserted only while the organization is below `max_sensors`.
-- Times   : stored in UTC like the rest of the platform (Lima = UTC-5).
-- Content : 4 zones, 7 IoT sensor nodes, 8 products, 23 stock movements, 62 physical events,
--           15 security alerts (6 open) and their traceability log entries.
-- Before  : export a full backup from phpMyAdmin (Export > Custom > Structure and data).
-- =====================================================================================

SET NAMES utf8mb4;

SET @org := (SELECT company_id FROM users WHERE username = 'fperez' LIMIT 1);
SET @w_ate := (SELECT id FROM warehouses WHERE company_id = @org AND name = 'Almacén Central Ate' LIMIT 1);
SET @w_callao := (SELECT id FROM warehouses WHERE company_id = @org AND name = 'Almacén Callao' LIMIT 1);
SET @w_wg := (SELECT id FROM warehouses WHERE company_id = @org AND name = 'Wintergreen' LIMIT 1);
SET @max_sensors := (SELECT max_sensors FROM subscriptions
                     WHERE company_id = @org AND status = 'ACTIVE' ORDER BY id DESC LIMIT 1);

-- -------------------------------------------------------------------------------------
-- 1. ZONES (not limited by the plan)
-- -------------------------------------------------------------------------------------
INSERT INTO `warehouse_zones` (`code`, `name`, `opening_shift_end`, `opening_shift_start`, `risk_level`, `warehouse_id`)
SELECT d.code, d.name, d.shift_end, d.shift_start, d.risk, d.wh
FROM (SELECT @w_ate AS wh, 'ZN-PAT' AS code, 'Patio de carga' AS name, 'HIGH' AS risk, '07:00' AS shift_start, '19:00' AS shift_end
  UNION ALL SELECT @w_ate, 'ZN-SRV', 'Sala de servidores', 'CRITICAL', '08:00', '18:00'
  UNION ALL SELECT @w_callao, 'ZN-ALM', 'Almacenaje general', 'MEDIUM', '07:00', '19:00'
  UNION ALL SELECT @w_callao, 'ZN-JAU', 'Jaula de alto valor', 'CRITICAL', '08:00', '18:00') d
WHERE d.wh IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM warehouse_zones z WHERE z.warehouse_id = d.wh AND z.code = d.code);

-- -------------------------------------------------------------------------------------
-- 2. IoT SENSOR NODES (one statement per node so the plan limit is checked each time)
-- -------------------------------------------------------------------------------------
INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'ONLINE', '2026-11-15 15:00:00', '2026-11-30 22:00:00', '24:6F:28:A1:00:04', 'ESP32 + MC-38', 'MAGNETIC_CONTACT', '2026-11-30 22:00:00', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_ate AND z.code = 'ZN-PAT'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:04')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'ONLINE', '2026-11-15 15:00:00', '2026-11-30 22:00:00', '24:6F:28:A1:00:05', 'ESP32 + SW-420', 'VIBRATION', '2026-11-30 22:00:00', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_ate AND z.code = 'ZN-SRV'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:05')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'ONLINE', '2026-11-15 15:00:00', '2026-11-30 22:00:00', '24:6F:28:A1:00:06', 'ESP32 + MC-38', 'MAGNETIC_CONTACT', '2026-11-30 22:00:00', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_callao AND z.code = 'ZN-ALM'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:06')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'ONLINE', '2026-11-15 15:00:00', '2026-11-30 22:00:00', '24:6F:28:A1:00:07', 'ESP32 + RC522', 'RFIDReader', '2026-11-30 22:00:00', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_callao AND z.code = 'ZN-JAU'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:07')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'ONLINE', '2026-11-15 15:00:00', '2026-11-30 22:00:00', '24:6F:28:A1:00:08', 'ESP32 + HC-SR501', 'MOTION', '2026-11-30 22:00:00', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_ate AND z.code = 'ZN-REC'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:08')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'ONLINE', '2026-11-15 15:00:00', '2026-11-30 22:00:00', '24:6F:28:A1:00:09', 'ESP32 + MC-38', 'MAGNETIC_CONTACT', '2026-11-30 22:00:00', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_wg AND z.code = 'ZONA 01'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:09')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

INSERT INTO `sensor_nodes` (`company_id`, `connection_status`, `created_at`, `last_ping_at`, `mac_address`, `model`, `sensor_type`, `updated_at`, `zone_id`)
SELECT @org, 'OFFLINE', '2026-11-15 15:00:00', '2026-11-26 22:09:30', '24:6F:28:A1:00:10', 'ESP32 + HC-SR501', 'MOTION', '2026-11-26 22:09:30', z.id
FROM warehouse_zones z
WHERE z.warehouse_id = @w_wg AND z.code = 'ZONE 02'
  AND NOT EXISTS (SELECT 1 FROM sensor_nodes s WHERE s.mac_address = '24:6F:28:A1:00:10')
  AND (SELECT COUNT(*) FROM sensor_nodes s2 WHERE s2.company_id = @org) < @max_sensors
LIMIT 1;

-- -------------------------------------------------------------------------------------
-- 3. PRODUCTS (current_stock = result of their stock movement history below)
-- -------------------------------------------------------------------------------------
INSERT INTO `products` (`category`, `company_id`, `created_at`, `created_by`, `current_stock`, `name`, `sku`, `unit`, `updated_at`)
SELECT d.category, @org, d.created_at, 'fperez', d.stock, d.name, d.sku, d.unit, d.updated_at
FROM (SELECT 'SW-001' AS sku, 'Switch Cisco CBS250 24 puertos' AS name, 'NETWORKING' AS category, 'UNIT' AS unit, '2026-11-15 14:00:00' AS created_at, 15 AS stock, '2026-11-26 13:40:00' AS updated_at
  UNION ALL SELECT 'AP-001', 'Access Point Ubiquiti U6 Lite', 'NETWORKING', 'UNIT', '2026-11-15 14:05:00', 9, '2026-11-27 14:50:00'
  UNION ALL SELECT 'MON-001', 'Monitor Dell 24" P2423', 'COMPUTING', 'UNIT', '2026-11-15 14:10:00', 8, '2026-11-29 14:10:00'
  UNION ALL SELECT 'UPS-001', 'UPS APC Back-UPS 1500VA', 'ELECTRONICS', 'UNIT', '2026-11-15 14:15:00', 5, '2026-11-30 15:45:00'
  UNION ALL SELECT 'NVR-001', 'Grabador NVR Hikvision 16 canales', 'SECURITY', 'UNIT', '2026-11-15 14:20:00', 4, '2026-11-26 16:30:00'
  UNION ALL SELECT 'SSD-001', 'Disco SSD Kingston 1TB', 'COMPUTING', 'UNIT', '2026-11-15 14:25:00', 9, '2026-11-28 15:20:00'
  UNION ALL SELECT 'CON-001', 'Conectores RJ45 Cat6 (bolsa x100)', 'ACCESSORIES', 'BOX', '2026-11-15 14:30:00', 8, '2026-11-30 13:30:00'
  UNION ALL SELECT 'TAB-001', 'Tablet Samsung Galaxy Tab A9', 'COMPUTING', 'UNIT', '2026-11-15 14:35:00', 5, '2026-11-23 15:00:00') d
WHERE @org IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM products p WHERE p.company_id = @org AND p.sku = d.sku);

-- -------------------------------------------------------------------------------------
-- 4. STOCK MOVEMENTS (previous/resulting stock chained per product)
-- -------------------------------------------------------------------------------------
INSERT INTO `stock_movements` (`company_id`, `justification`, `occurred_at`, `performed_by`, `previous_stock`, `product_id`, `quantity`, `resulting_stock`, `type`, `warehouse_id`)
SELECT @org, d.just, d.at, d.actor, d.prev, p.id, d.qty, d.res, d.type, d.wh
FROM (SELECT '2026-11-16 14:00:00' AS at, @w_ate AS wh, 'SW-001' AS sku, 'ENTRY' AS type, 12 AS qty, 0 AS prev, 12 AS res, 'ksandoval' AS actor, NULL AS just
  UNION ALL SELECT '2026-11-16 15:10:00', @w_ate, 'AP-001', 'ENTRY', 20, 0, 20, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-16 16:20:00', @w_ate, 'MON-001', 'ENTRY', 15, 0, 15, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-17 14:05:00', @w_callao, 'UPS-001', 'ENTRY', 10, 0, 10, 'lanahua', NULL
  UNION ALL SELECT '2026-11-17 15:30:00', @w_callao, 'NVR-001', 'ENTRY', 6, 0, 6, 'lanahua', NULL
  UNION ALL SELECT '2026-11-17 16:45:00', @w_callao, 'SSD-001', 'ENTRY', 25, 0, 25, 'lanahua', NULL
  UNION ALL SELECT '2026-11-18 13:30:00', @w_ate, 'CON-001', 'ENTRY', 30, 0, 30, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-18 15:00:00', @w_callao, 'TAB-001', 'ENTRY', 8, 0, 8, 'lanahua', NULL
  UNION ALL SELECT '2026-11-19 14:20:00', @w_ate, 'SW-001', 'EXIT', 3, 12, 9, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-20 15:40:00', @w_ate, 'AP-001', 'EXIT', 6, 20, 14, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-21 13:50:00', @w_callao, 'SSD-001', 'EXIT', 10, 25, 15, 'lanahua', NULL
  UNION ALL SELECT '2026-11-22 16:10:00', @w_ate, 'MON-001', 'EXIT', 4, 15, 11, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-23 14:30:00', @w_callao, 'TAB-001', 'EXIT', 2, 8, 6, 'lanahua', NULL
  UNION ALL SELECT '2026-11-23 15:00:00', @w_callao, 'TAB-001', 'RECONCILIATION', 5, 6, 5, 'lanahua', 'Conteo físico tras apertura fuera de turno en la jaula: falta 1 tablet'
  UNION ALL SELECT '2026-11-24 15:15:00', @w_ate, 'CON-001', 'EXIT', 12, 30, 18, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-25 14:00:00', @w_callao, 'UPS-001', 'EXIT', 3, 10, 7, 'lanahua', NULL
  UNION ALL SELECT '2026-11-26 13:40:00', @w_ate, 'SW-001', 'ENTRY', 6, 9, 15, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-26 16:30:00', @w_callao, 'NVR-001', 'EXIT', 2, 6, 4, 'lanahua', NULL
  UNION ALL SELECT '2026-11-27 14:50:00', @w_ate, 'AP-001', 'EXIT', 5, 14, 9, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-28 15:20:00', @w_callao, 'SSD-001', 'EXIT', 6, 15, 9, 'lanahua', NULL
  UNION ALL SELECT '2026-11-29 14:10:00', @w_ate, 'MON-001', 'EXIT', 3, 11, 8, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-30 13:30:00', @w_ate, 'CON-001', 'EXIT', 10, 18, 8, 'ksandoval', NULL
  UNION ALL SELECT '2026-11-30 15:45:00', @w_callao, 'UPS-001', 'EXIT', 2, 7, 5, 'lanahua', NULL) d
JOIN products p ON p.company_id = @org AND p.sku = d.sku
WHERE d.wh IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM stock_movements m WHERE m.product_id = p.id AND m.occurred_at = d.at AND m.type = d.type);

-- -------------------------------------------------------------------------------------
-- 5. PHYSICAL EVENTS sent by the ESP32 nodes
-- -------------------------------------------------------------------------------------
INSERT INTO `physical_events` (`company_id`, `event_type`, `occurred_at`, `reconciled`, `sensor_node_id`, `zone_id`)
SELECT @org, d.etype, d.at, IF(d.rec = 1, b'1', b'0'), s.id, s.zone_id
FROM (SELECT '24:6F:28:A1:00:04' AS mac, 'DOOR_OPENED' AS etype, '2026-11-16 14:02:00' AS at, 0 AS rec
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-16 14:06:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-16 15:12:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-16 15:16:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'DOOR_OPENED', '2026-11-16 16:22:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'DOOR_CLOSED', '2026-11-16 16:26:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-17 14:07:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-17 14:11:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-17 15:32:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_CLOSED', '2026-11-17 15:36:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-17 16:47:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-17 16:51:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-18 13:32:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-18 13:36:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-18 15:02:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_CLOSED', '2026-11-18 15:06:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-19 03:20:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_CLOSED', '2026-11-19 03:24:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-19 14:22:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-19 14:26:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-20 15:42:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-20 15:46:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-21 13:52:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-21 13:56:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-21 18:40:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-21 18:43:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'DOOR_OPENED', '2026-11-22 16:12:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'DOOR_CLOSED', '2026-11-22 16:16:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-23 03:15:00', 1
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_CLOSED', '2026-11-23 03:21:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-23 14:32:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_CLOSED', '2026-11-23 14:36:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-24 15:17:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-24 15:21:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_OPENED', '2026-11-25 04:50:00', 1
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_CLOSED', '2026-11-25 05:02:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-25 14:02:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-25 14:06:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-26 13:42:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-26 13:46:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-26 16:32:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_CLOSED', '2026-11-26 16:36:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:10', 'NODE_DISCONNECTED', '2026-11-26 22:09:30', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-27 14:52:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-27 14:56:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-27 17:25:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-27 17:30:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-28 02:40:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-28 02:47:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-28 15:22:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-28 15:26:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'DOOR_OPENED', '2026-11-29 14:12:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'DOOR_CLOSED', '2026-11-29 14:16:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_OPENED', '2026-11-29 23:30:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_CLOSED', '2026-11-29 23:39:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-30 13:32:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_CLOSED', '2026-11-30 13:36:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:09', 'DOOR_OPENED', '2026-11-30 15:05:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:09', 'DOOR_CLOSED', '2026-11-30 15:09:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-30 15:47:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_CLOSED', '2026-11-30 15:51:00', 0
  UNION ALL SELECT '24:6F:28:A1:00:08', 'NODE_DISCONNECTED', '2026-11-30 16:20:00', 0) d
JOIN sensor_nodes s ON s.company_id = @org AND s.mac_address = d.mac
WHERE NOT EXISTS (SELECT 1 FROM physical_events e WHERE e.sensor_node_id = s.id AND e.occurred_at = d.at AND e.event_type = d.etype);

-- -------------------------------------------------------------------------------------
-- 6. SECURITY ALERTS raised by those events (same rules as PhysicalEventAlertHandler)
-- -------------------------------------------------------------------------------------
INSERT INTO `security_alerts` (`alert_type`, `justification`, `message`, `physical_event_id`, `raised_at`, `resolved_at`, `resolved_by`, `severity`, `status`, `warehouse_id`, `zone_id`)
SELECT d.atype, d.just, d.msg, e.id, d.raised, d.res_at, d.res_by, d.sev, d.status, z.warehouse_id, e.zone_id
FROM (SELECT '24:6F:28:A1:00:07' AS mac, 'DOOR_OPENED' AS etype, '2026-11-19 03:20:00' AS at, 'UNAUTHORIZED_ACCESS' AS atype, 'CRITICAL' AS sev, 'FALSE_ALARM' AS status, 'Apertura de la Jaula de alto valor fuera del turno autorizado (22:20)' AS msg, 'Ronda de vigilancia nocturna autorizada por el jefe de seguridad' AS just, '2026-11-19 03:20:05' AS raised, '2026-11-19 13:10:00' AS res_at, 'lanahua' AS res_by
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-19 03:20:00', 'DISCREPANCY', 'MINOR', 'FALSE_ALARM', 'Apertura en la Jaula de alto valor sin movimiento de stock en los 5 minutos previos', 'Inventario verificado: sin diferencias', '2026-11-19 03:20:05', '2026-11-19 13:15:00', 'lanahua'
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-21 18:40:00', 'DISCREPANCY', 'MINOR', 'FALSE_ALARM', 'Apertura en el Patio de carga sin movimiento de stock en los 5 minutos previos', 'Ingreso del personal de limpieza programado', '2026-11-21 18:40:05', '2026-11-21 19:30:00', 'lanahua'
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-23 03:15:00', 'UNAUTHORIZED_ACCESS', 'CRITICAL', 'RECONCILED', 'Apertura de la Jaula de alto valor fuera del turno autorizado (22:15)', 'Se identificó al responsable; stock de tablets conciliado tras el conteo', '2026-11-23 03:15:05', '2026-11-23 15:05:00', 'fperez'
  UNION ALL SELECT '24:6F:28:A1:00:07', 'DOOR_OPENED', '2026-11-23 03:15:00', 'DISCREPANCY', 'MINOR', 'RECONCILED', 'Apertura en la Jaula de alto valor sin movimiento de stock en los 5 minutos previos', 'Conteo físico: faltaba 1 tablet Samsung Galaxy Tab A9; inventario ajustado', '2026-11-23 03:15:05', '2026-11-23 15:02:00', 'lanahua'
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_OPENED', '2026-11-25 04:50:00', 'UNAUTHORIZED_ACCESS', 'CRITICAL', 'FALSE_ALARM', 'Vibración/apertura en la Sala de servidores fuera del turno autorizado (23:50)', 'Técnico de TI autorizado para mantenimiento de emergencia', '2026-11-25 04:50:05', '2026-11-25 13:20:00', 'fperez'
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_OPENED', '2026-11-25 04:50:00', 'DISCREPANCY', 'MINOR', 'RECONCILED', 'Actividad en la Sala de servidores sin movimiento de stock en los 5 minutos previos', 'Conteo físico de equipos sin diferencias', '2026-11-25 04:50:05', '2026-11-25 13:25:00', 'lanahua'
  UNION ALL SELECT '24:6F:28:A1:00:10', 'NODE_DISCONNECTED', '2026-11-26 22:09:30', 'NODE_DISCONNECTION', 'MAJOR', 'OPEN', 'El sensor 24:6F:28:A1:00:10 de MainLoop perdió conexión', NULL, '2026-11-26 22:09:35', NULL, NULL
  UNION ALL SELECT '24:6F:28:A1:00:06', 'DOOR_OPENED', '2026-11-27 17:25:00', 'DISCREPANCY', 'MINOR', 'FALSE_ALARM', 'Apertura en Almacenaje general sin movimiento de stock en los 5 minutos previos', 'Inspección de seguridad programada (Defensa Civil)', '2026-11-27 17:25:05', '2026-11-27 18:00:00', 'lanahua'
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-28 02:40:00', 'UNAUTHORIZED_ACCESS', 'CRITICAL', 'OPEN', 'Apertura del Patio de carga fuera del turno autorizado (21:40)', NULL, '2026-11-28 02:40:05', NULL, NULL
  UNION ALL SELECT '24:6F:28:A1:00:04', 'DOOR_OPENED', '2026-11-28 02:40:00', 'DISCREPANCY', 'MINOR', 'OPEN', 'Apertura en el Patio de carga sin movimiento de stock en los 5 minutos previos', NULL, '2026-11-28 02:40:05', NULL, NULL
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_OPENED', '2026-11-29 23:30:00', 'UNAUTHORIZED_ACCESS', 'CRITICAL', 'OPEN', 'Vibración/apertura en la Sala de servidores fuera del turno autorizado (18:30)', NULL, '2026-11-29 23:30:05', NULL, NULL
  UNION ALL SELECT '24:6F:28:A1:00:05', 'DOOR_OPENED', '2026-11-29 23:30:00', 'DISCREPANCY', 'MINOR', 'OPEN', 'Actividad en la Sala de servidores sin movimiento de stock en los 5 minutos previos', NULL, '2026-11-29 23:30:05', NULL, NULL
  UNION ALL SELECT '24:6F:28:A1:00:09', 'DOOR_OPENED', '2026-11-30 15:05:00', 'DISCREPANCY', 'MINOR', 'OPEN', 'Apertura en BlueRidge sin movimiento de stock en los 5 minutos previos', NULL, '2026-11-30 15:05:05', NULL, NULL
  UNION ALL SELECT '24:6F:28:A1:00:08', 'NODE_DISCONNECTED', '2026-11-30 16:20:00', 'NODE_DISCONNECTION', 'MAJOR', 'FALSE_ALARM', 'El sensor 24:6F:28:A1:00:08 de Recepción perdió conexión', 'Corte de energía programado; el nodo se reconectó a las 11:35', '2026-11-30 16:20:05', '2026-11-30 17:00:00', 'lanahua') d
JOIN sensor_nodes s ON s.company_id = @org AND s.mac_address = d.mac
JOIN physical_events e ON e.sensor_node_id = s.id AND e.occurred_at = d.at AND e.event_type = d.etype
JOIN warehouse_zones z ON z.id = e.zone_id
WHERE NOT EXISTS (SELECT 1 FROM security_alerts a WHERE a.physical_event_id = e.id AND a.alert_type = d.atype);

-- -------------------------------------------------------------------------------------
-- 7. TRACEABILITY LOG, built from the rows above with the same texts as TraceabilityEventHandler.
--    It also back-fills records of older rows of the organization that predate the log.
-- -------------------------------------------------------------------------------------
-- 7.1 Sensor nodes registered (only the nodes of this script)
INSERT INTO `traceability_records` (`company_id`, `warehouse_id`, `zone_id`, `record_type`, `event_type`, `entity_type`, `entity_id`, `actor`, `actor_user_id`, `description`, `occurred_at`, `recorded_at`)
SELECT @org, z.warehouse_id, s.zone_id, 'SENSOR_MANAGEMENT', 'SENSOR_NODE_REGISTERED', 'SENSOR_NODE', s.mac_address, 'fperez',
       (SELECT u.id FROM users u WHERE u.username = 'fperez'),
       CONCAT('Sensor node ', s.mac_address, ' (', s.sensor_type, ') registered in zone ', s.zone_id, '.'), s.created_at, s.created_at
FROM sensor_nodes s JOIN warehouse_zones z ON z.id = s.zone_id
WHERE s.company_id = @org AND s.mac_address IN ('24:6F:28:A1:00:04', '24:6F:28:A1:00:05', '24:6F:28:A1:00:06', '24:6F:28:A1:00:07', '24:6F:28:A1:00:08', '24:6F:28:A1:00:09', '24:6F:28:A1:00:10')
  AND NOT EXISTS (SELECT 1 FROM traceability_records t WHERE t.company_id = @org AND t.event_type = 'SENSOR_NODE_REGISTERED' AND t.entity_id = s.mac_address);

-- 7.2 Products added to the catalog (only the products of this script)
INSERT INTO `traceability_records` (`company_id`, `warehouse_id`, `zone_id`, `record_type`, `event_type`, `entity_type`, `entity_id`, `actor`, `actor_user_id`, `description`, `occurred_at`, `recorded_at`)
SELECT @org, NULL, NULL, 'PRODUCT_CATALOG', 'PRODUCT_CREATED', 'PRODUCT', p.sku, COALESCE(p.created_by, 'SYSTEM'),
       (SELECT u.id FROM users u WHERE u.username = p.created_by AND u.company_id = @org),
       CONCAT('Product ', p.sku, ' added to the catalog.'), p.created_at, p.created_at
FROM products p
WHERE p.company_id = @org AND p.sku IN ('SW-001', 'AP-001', 'MON-001', 'UPS-001', 'NVR-001', 'SSD-001', 'CON-001', 'TAB-001')
  AND NOT EXISTS (SELECT 1 FROM traceability_records t WHERE t.company_id = @org AND t.event_type = 'PRODUCT_CREATED' AND t.entity_id = p.sku);

-- 7.3 Stock movements of the organization
INSERT INTO `traceability_records` (`company_id`, `warehouse_id`, `zone_id`, `record_type`, `event_type`, `entity_type`, `entity_id`, `actor`, `actor_user_id`, `description`, `occurred_at`, `recorded_at`)
SELECT @org, m.warehouse_id, NULL,
       IF(m.type = 'RECONCILIATION', 'DISCREPANCY', 'INVENTORY_MOVEMENT'),
       CONCAT('STOCK_', m.type), 'PRODUCT', CAST(m.product_id AS CHAR), m.performed_by,
       (SELECT u.id FROM users u WHERE u.username = m.performed_by AND u.company_id = @org),
       CONCAT(m.type, ' of ', m.quantity, ' unit(s) of product ', m.product_id, '; resulting stock ', m.resulting_stock, '.'),
       m.occurred_at, m.occurred_at
FROM stock_movements m
WHERE m.company_id = @org
  AND NOT EXISTS (SELECT 1 FROM traceability_records t WHERE t.company_id = @org AND t.event_type = CONCAT('STOCK_', m.type)
                  AND t.entity_id = CAST(m.product_id AS CHAR) AND t.occurred_at = m.occurred_at);

-- 7.4 Physical events of the organization
INSERT INTO `traceability_records` (`company_id`, `warehouse_id`, `zone_id`, `record_type`, `event_type`, `entity_type`, `entity_id`, `actor`, `actor_user_id`, `description`, `occurred_at`, `recorded_at`)
SELECT @org, z.warehouse_id, e.zone_id,
       IF(e.event_type = 'NODE_DISCONNECTED', 'NODE_DISCONNECTION', 'PHYSICAL_ACCESS'),
       CONCAT('PHYSICAL_EVENT_', e.event_type), 'SENSOR_NODE', CAST(e.sensor_node_id AS CHAR), 'SYSTEM', NULL,
       CASE e.event_type
         WHEN 'DOOR_OPENED' THEN CONCAT('Door opened: physical access detected by sensor node ', e.sensor_node_id, '.')
         WHEN 'DOOR_CLOSED' THEN CONCAT('Door closed: reported by sensor node ', e.sensor_node_id, '.')
         ELSE CONCAT('Sensor node ', e.sensor_node_id, ' disconnected.')
       END,
       e.occurred_at, e.occurred_at
FROM physical_events e JOIN warehouse_zones z ON z.id = e.zone_id
WHERE e.company_id = @org
  AND NOT EXISTS (SELECT 1 FROM traceability_records t WHERE t.company_id = @org AND t.event_type = CONCAT('PHYSICAL_EVENT_', e.event_type)
                  AND t.entity_id = CAST(e.sensor_node_id AS CHAR) AND t.occurred_at = e.occurred_at);

-- 7.5 Security alerts raised (alerts of the organization's warehouses)
INSERT INTO `traceability_records` (`company_id`, `warehouse_id`, `zone_id`, `record_type`, `event_type`, `entity_type`, `entity_id`, `actor`, `actor_user_id`, `description`, `occurred_at`, `recorded_at`)
SELECT @org, a.warehouse_id, a.zone_id,
       CASE a.alert_type WHEN 'DISCREPANCY' THEN 'DISCREPANCY' WHEN 'NODE_DISCONNECTION' THEN 'NODE_DISCONNECTION' ELSE 'SECURITY_ALERT' END,
       'SECURITY_ALERT_RAISED', 'PHYSICAL_EVENT', CAST(a.physical_event_id AS CHAR), 'SYSTEM', NULL,
       CONCAT(a.severity, ' ', a.alert_type, ' alert raised.'), a.raised_at, a.raised_at
FROM security_alerts a JOIN warehouses w ON w.id = a.warehouse_id AND w.company_id = @org
WHERE NOT EXISTS (SELECT 1 FROM traceability_records t WHERE t.company_id = @org AND t.event_type = 'SECURITY_ALERT_RAISED'
                  AND t.entity_id <=> CAST(a.physical_event_id AS CHAR) AND t.occurred_at = a.raised_at
                  AND t.description = CONCAT(a.severity, ' ', a.alert_type, ' alert raised.'));

-- 7.6 Security alerts closed (reconciled or false alarm)
INSERT INTO `traceability_records` (`company_id`, `warehouse_id`, `zone_id`, `record_type`, `event_type`, `entity_type`, `entity_id`, `actor`, `actor_user_id`, `description`, `occurred_at`, `recorded_at`)
SELECT @org, a.warehouse_id, a.zone_id, 'SECURITY_ALERT', CONCAT('SECURITY_ALERT_', a.status), 'SECURITY_ALERT', CAST(a.id AS CHAR),
       COALESCE(a.resolved_by, 'SYSTEM'),
       (SELECT u.id FROM users u WHERE u.username = a.resolved_by AND u.company_id = @org),
       CONCAT('Alert ', a.id, ' closed as ', a.status, '.'), a.resolved_at, a.resolved_at
FROM security_alerts a JOIN warehouses w ON w.id = a.warehouse_id AND w.company_id = @org
WHERE a.status <> 'OPEN' AND a.resolved_at IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM traceability_records t WHERE t.company_id = @org AND t.event_type = CONCAT('SECURITY_ALERT_', a.status)
                  AND t.entity_id = CAST(a.id AS CHAR));

-- -------------------------------------------------------------------------------------
-- 8. CHECK (read only): what the organization of fperez has now
-- -------------------------------------------------------------------------------------
SELECT 'zones' AS item, COUNT(*) AS total FROM warehouse_zones z JOIN warehouses w ON w.id = z.warehouse_id WHERE w.company_id = @org
UNION ALL SELECT 'sensor nodes', COUNT(*) FROM sensor_nodes WHERE company_id = @org
UNION ALL SELECT 'products', COUNT(*) FROM products WHERE company_id = @org
UNION ALL SELECT 'stock movements', COUNT(*) FROM stock_movements WHERE company_id = @org
UNION ALL SELECT 'physical events', COUNT(*) FROM physical_events WHERE company_id = @org
UNION ALL SELECT 'security alerts', COUNT(*) FROM security_alerts a JOIN warehouses w ON w.id = a.warehouse_id WHERE w.company_id = @org
UNION ALL SELECT 'open alerts', COUNT(*) FROM security_alerts a JOIN warehouses w ON w.id = a.warehouse_id WHERE w.company_id = @org AND a.status = 'OPEN'
UNION ALL SELECT 'traceability records', COUNT(*) FROM traceability_records WHERE company_id = @org;
