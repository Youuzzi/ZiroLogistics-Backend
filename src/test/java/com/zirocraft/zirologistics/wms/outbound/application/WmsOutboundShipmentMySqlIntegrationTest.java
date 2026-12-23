package com.zirocraft.zirologistics.wms.outbound.application;

import com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException;

import com.zirocraft.zirologistics.wms.WmsRuntimeApplication;
import com.zirocraft.zirologistics.wms.inbound.application.WmsInboundReceivingService;
import com.zirocraft.zirologistics.wms.picking.application.WmsPickingManagementService;
import com.zirocraft.zirologistics.wms.packing.application.WmsPackingManagementService;
import com.zirocraft.zirologistics.wms.shipping.application.WmsShippingManagementService;
import com.zirocraft.zirologistics.wms.transfer.application.WmsInterWarehouseTransferService;
import com.zirocraft.zirologistics.wms.security.application.WmsAuthenticatedPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = WmsRuntimeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@ActiveProfiles("wms")
@Tag("adversarial")
class WmsOutboundShipmentMySqlIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_outbound_test")
            .withUsername("zirowms_outbound_test")
            .withPassword("zirowms_outbound_test");

    @DynamicPropertySource
    static void configureWmsDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.flyway.locations", () -> "classpath:db/wms-migration");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired private WmsOutboundShipmentService shipmentService;
    @Autowired private WmsInboundReceivingService inboundService;
    @Autowired private WmsPickingManagementService pickingService;
    @Autowired private WmsPackingManagementService packingService;
    @Autowired private WmsShippingManagementService shippingService;
    @Autowired private WmsInterWarehouseTransferService transferService;
    @Autowired private JdbcTemplate jdbc;
    private Fixture fixture;

    @BeforeEach
    void setUp() {
        fixture = fixture("NONE");
        receive(fixture, "5.0000", List.of());
    }

    @Test
    void partialAllocationReservesStockAndReleaseRequiresFullAllocation() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");

        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("3.0000"), List.of()))));

        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(new BigDecimal("3.0000"), reserved(fixture));
        assertEquals(new BigDecimal("2.0000"), available(fixture));
        assertThrows(IllegalStateException.class, () -> shipmentService.release(fixture.principal(), shipmentId));

        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("2.0000"), List.of()))));
        assertEquals(new BigDecimal("5.0000"), reserved(fixture));
        assertEquals("RELEASED", shipmentService.release(fixture.principal(), shipmentId).get("status"));
        assertEquals("RELEASED", shipmentStatus(fixture, shipmentId));
    }

    @Test
    void overAllocationRollsBackReservationAndAllocationRows() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");

        assertThrows(IllegalArgumentException.class, () -> shipmentService.allocate(
                fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0001"), List.of())))));

        assertEquals(BigDecimal.ZERO.setScale(4), reserved(fixture));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM outbound_shipment_allocations a
                JOIN outbound_shipment_lines l
                  ON l.id = a.outbound_shipment_line_id AND l.tenant_id = a.tenant_id
                WHERE a.tenant_id = ? AND l.public_id = ?
                """, fixture.tenantId(), lineId));
    }

    @Test
    void serialAllocationMustMatchQuantityAndCannotBeAllocatedTwice() {
        Fixture serialFixture = fixture("SERIAL");
        receive(serialFixture, "2.0000", List.of("OUT-" + UUID.randomUUID(), "OUT-" + UUID.randomUUID()));
        List<String> serialIds = jdbc.queryForList("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? ORDER BY serial_number
                """, String.class, serialFixture.tenantId());
        String firstShipment = createShipment(serialFixture);
        String firstLine = addLine(serialFixture, firstShipment, "1.0000");

        assertThrows(IllegalArgumentException.class, () -> shipmentService.allocate(
                serialFixture.principal(), firstShipment, firstLine,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                serialFixture.receivingLocationPublicId(), null, BigDecimal.ONE, List.of())))));

        shipmentService.allocate(serialFixture.principal(), firstShipment, firstLine,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                serialFixture.receivingLocationPublicId(), null, BigDecimal.ONE,
                                List.of(serialIds.getFirst())))));

        String secondShipment = createShipment(serialFixture);
        String secondLine = addLine(serialFixture, secondShipment, "1.0000");
        assertThrows(IllegalStateException.class, () -> shipmentService.allocate(
                serialFixture.principal(), secondShipment, secondLine,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                serialFixture.receivingLocationPublicId(), null, BigDecimal.ONE,
                                List.of(serialIds.getFirst()))))));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM outbound_shipment_line_serials
                WHERE tenant_id = ? AND serial_id =
                  (SELECT id FROM inventory_serials WHERE tenant_id = ? AND public_id = ?)
                  AND status = 'ALLOCATED'
                """, serialFixture.tenantId(), serialFixture.tenantId(), serialIds.getFirst()));
    }


    @Test
    void outboundAllocationRequiresInventoryReservePermissionIndependently() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        revokePermission(fixture, "WMS_INVENTORY_RESERVE");

        assertThrows(AccessDeniedException.class, () -> shipmentService.allocate(
                fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null,
                                new BigDecimal("2.0000"), List.of())))));

        assertEquals(BigDecimal.ZERO.setScale(4), reserved(fixture));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM outbound_shipment_allocations a
                JOIN outbound_shipment_lines l
                  ON l.id = a.outbound_shipment_line_id AND l.tenant_id = a.tenant_id
                WHERE a.tenant_id = ? AND l.public_id = ?
                """, fixture.tenantId(), lineId));
    }

    @Test
    void outboundAllocationRequiresAllocatePermissionEvenWhenReserveIsGranted() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        revokePermission(fixture, "WMS_OUTBOUND_SHIPMENT_ALLOCATE");

        assertThrows(AccessDeniedException.class, () -> shipmentService.allocate(
                fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null,
                                new BigDecimal("2.0000"), List.of())))));

        assertEquals(BigDecimal.ZERO.setScale(4), reserved(fixture));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM outbound_shipment_allocations a
                JOIN outbound_shipment_lines l
                  ON l.id = a.outbound_shipment_line_id AND l.tenant_id = a.tenant_id
                WHERE a.tenant_id = ? AND l.public_id = ?
                """, fixture.tenantId(), lineId));
    }

    @Test
    void pickingConfirmationRequiresInventoryReserveInAdditionToPickingConfirm() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null,
                                new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);
        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(
                        shipmentId, "PICK-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);

        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id = ? AND public_id = ?",
                Long.class, fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id, tenant_id, warehouse_id, location_code,
                    location_name, location_type, status)
                VALUES (?, ?, ?, ?, 'Staging', 'STAGING', 'ACTIVE')
                """, staging, fixture.tenantId(), warehouseId,
                "STG_" + UUID.randomUUID().toString().substring(0, 8));

        int ledgerBefore = count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id = ?", fixture.tenantId());
        revokePermission(fixture, "WMS_INVENTORY_RESERVE");

        assertThrows(AccessDeniedException.class, () -> pickingService.confirm(
                fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("2.0000"), staging, List.of(), null)));

        assertEquals(new BigDecimal("5.0000"), reserved(fixture));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(ledgerBefore, count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id = ?", fixture.tenantId()));
        assertEquals(new BigDecimal("0.0000"), jdbc.queryForObject("""
                SELECT picked_qty FROM picking_task_lines
                WHERE tenant_id = ?
                  AND picking_task_id = (SELECT id FROM picking_tasks WHERE tenant_id = ? AND public_id = ?)
                  AND line_number = 1
                """, BigDecimal.class, fixture.tenantId(), fixture.tenantId(), taskId));
    }

    @Test
    void pickingConfirmationRequiresPickingPermissionEvenWhenInventoryReserveIsGranted() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null,
                                new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);
        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(
                        shipmentId, "PICK-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);

        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id = ? AND public_id = ?",
                Long.class, fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id, tenant_id, warehouse_id, location_code,
                    location_name, location_type, status)
                VALUES (?, ?, ?, ?, 'Staging', 'STAGING', 'ACTIVE')
                """, staging, fixture.tenantId(), warehouseId,
                "STG_" + UUID.randomUUID().toString().substring(0, 8));

        int ledgerBefore = count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id = ?", fixture.tenantId());
        revokePermission(fixture, "WMS_PICKING_CONFIRM");

        assertThrows(AccessDeniedException.class, () -> pickingService.confirm(
                fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("2.0000"), staging, List.of(), null)));

        assertEquals(new BigDecimal("5.0000"), reserved(fixture));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(ledgerBefore, count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id = ?", fixture.tenantId()));
        assertEquals(new BigDecimal("0.0000"), jdbc.queryForObject("""
                SELECT picked_qty FROM picking_task_lines
                WHERE tenant_id = ?
                  AND picking_task_id = (SELECT id FROM picking_tasks WHERE tenant_id = ? AND public_id = ?)
                  AND line_number = 1
                """, BigDecimal.class, fixture.tenantId(), fixture.tenantId(), taskId));
    }

    @Test
    void pickingConsumesReservationAndMovesStockToStagingAtomically() {
        String shipmentId=createShipment(fixture);
        String lineId=addLine(fixture,shipmentId,"5.0000");
        shipmentService.allocate(fixture.principal(),shipmentId,lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(),null,new BigDecimal("5.0000"),List.of()))));
        shipmentService.release(fixture.principal(),shipmentId);
        String taskId=(String)pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-"+UUID.randomUUID().toString().substring(0,8),"NORMAL",null)).get("public_id");
        pickingService.assign(fixture.principal(),taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(),taskId);

        String staging=UUID.randomUUID().toString();
        long warehouseId=jdbc.queryForObject("SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class,fixture.tenantId(),fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Staging','STAGING','ACTIVE')
                """,staging,fixture.tenantId(),warehouseId,"STG_"+UUID.randomUUID().toString().substring(0,8));

        pickingService.confirm(fixture.principal(),taskId,1,
                new WmsPickingManagementService.ConfirmPickingCommand(UUID.randomUUID(),
                        new BigDecimal("2.0000"),staging,List.of(),null));
        assertEquals(new BigDecimal("3.0000"),reserved(fixture));
        assertEquals(new BigDecimal("5.0000"),onHand(fixture));
        assertEquals(new BigDecimal("2.0000"),jdbc.queryForObject("""
                SELECT COALESCE(SUM(on_hand_qty),0.0000) FROM inventory_balances
                WHERE tenant_id=? AND location_id=(SELECT id FROM warehouse_locations WHERE tenant_id=? AND public_id=?)
                """,BigDecimal.class,fixture.tenantId(),fixture.tenantId(),staging));

        Map<String,Object> completed=pickingService.confirm(fixture.principal(),taskId,1,
                new WmsPickingManagementService.ConfirmPickingCommand(UUID.randomUUID(),
                        new BigDecimal("3.0000"),staging,List.of(),null));
        assertEquals("COMPLETED",completed.get("status"));
        assertEquals("PICKED",shipmentStatus(fixture,shipmentId));
        assertEquals(BigDecimal.ZERO.setScale(4),reserved(fixture));
        assertEquals(new BigDecimal("5.0000"),onHand(fixture));
    }

    @Test
    void packingRequiresPickedQuantitiesAndSealedPackagesBeforeShipmentBecomesPacked() {
        String shipmentId=createShipment(fixture);
        String lineId=addLine(fixture,shipmentId,"5.0000");
        shipmentService.allocate(fixture.principal(),shipmentId,lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(),null,new BigDecimal("5.0000"),List.of()))));
        shipmentService.release(fixture.principal(),shipmentId);
        String taskId=(String)pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-"+UUID.randomUUID().toString().substring(0,8),"NORMAL",null)).get("public_id");
        pickingService.assign(fixture.principal(),taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(),taskId);
        String staging=UUID.randomUUID().toString();
        long warehouseId=jdbc.queryForObject("SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class,fixture.tenantId(),fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Staging','STAGING','ACTIVE')
                """,staging,fixture.tenantId(),warehouseId,"STG_"+UUID.randomUUID().toString().substring(0,8));
        UUID pickingRequestId = UUID.randomUUID();
        pickingService.confirm(fixture.principal(),taskId,1,
                new WmsPickingManagementService.ConfirmPickingCommand(pickingRequestId,
                        new BigDecimal("5.0000"),staging,List.of(),null));

        int ledgerBefore=count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?",fixture.tenantId());
        String sessionId=(String)packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-"+UUID.randomUUID().toString().substring(0,8),null)).get("public_id");
        assertEquals("DRAFT",packingService.get(fixture.principal(),sessionId).get("status"));
        packingService.ready(fixture.principal(),sessionId);
        packingService.assign(fixture.principal(),sessionId,
                new WmsPackingManagementService.AssignSessionCommand(fixture.membershipPublicId()));
        packingService.start(fixture.principal(),sessionId);
        String packageId=(String)packingService.createPackage(fixture.principal(),sessionId,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-"+UUID.randomUUID().toString().substring(0,8),"CARTON",
                        null,null,null,null,null)).get("public_id");

        assertThrows(IllegalStateException.class,()->packingService.complete(fixture.principal(),sessionId));
        packingService.addLine(fixture.principal(),sessionId,packageId,
                new WmsPackingManagementService.AddPackageLineCommand(UUID.randomUUID(),1,
                        new BigDecimal("5.0000"),List.of(),null));
        packingService.sealPackage(fixture.principal(),sessionId,packageId);
        Map<String,Object> completed=packingService.complete(fixture.principal(),sessionId);

        assertEquals("COMPLETED",completed.get("status"));
        assertEquals("PACKED",shipmentStatus(fixture,shipmentId));
        assertEquals(ledgerBefore,count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?",fixture.tenantId()));
        assertEquals(new BigDecimal("5.0000"),onHand(fixture));

        int ledgerBeforeShipping=count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?",fixture.tenantId());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> shippingService.ship(fixture.principal(), shipmentId,
                        new WmsShippingManagementService.ShipCommand(
                                UUID.randomUUID(), null, "SAME-ACTOR-" + UUID.randomUUID(), null)));
        assertEquals("PACKED", shipmentStatus(fixture, shipmentId));
        assertEquals(ledgerBeforeShipping,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?",fixture.tenantId()));
        Fixture otherTenant = fixture("NONE");
        int foreignLedgerBefore = count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", otherTenant.tenantId());
        int foreignAuditBefore = count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", otherTenant.tenantId());
        assertThrows(WmsResourceNotFoundException.class,
                () -> shippingService.ship(otherTenant.principal(), shipmentId,
                        new WmsShippingManagementService.ShipCommand(
                                UUID.randomUUID(), null, "FOREIGN-TRACK-" + UUID.randomUUID(), null)));
        assertEquals("PACKED", shipmentStatus(fixture, shipmentId));
        assertEquals(ledgerBeforeShipping,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(foreignLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", otherTenant.tenantId()));
        assertEquals(foreignAuditBefore,
                count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", otherTenant.tenantId()));
        WmsAuthenticatedPrincipal shippingPrincipal = independentShippingPrincipal(fixture);
        long shippingActorMembershipId = shippingPrincipal.membershipId();
        UUID shippingRequestId = UUID.randomUUID();
        Map<String,Object> shipped=shippingService.ship(shippingPrincipal,shipmentId,
                new WmsShippingManagementService.ShipCommand(shippingRequestId,null,"TRACK-"+UUID.randomUUID(),null));
        assertEquals("SHIPPED",shipped.get("status"));
        assertEquals("SHIPPED",shipmentStatus(fixture,shipmentId));
        assertEquals(BigDecimal.ZERO.setScale(4),onHand(fixture));
        assertEquals(ledgerBeforeShipping+1,count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?",fixture.tenantId()));
        assertEquals(1,count("""
                SELECT COUNT(*) FROM inventory_ledger
                WHERE tenant_id=? AND movement_type='ISSUE' AND quantity_delta<0
                """,fixture.tenantId()));
        assertThrows(IllegalStateException.class,()->shippingService.ship(independentShippingPrincipal(fixture),shipmentId,
                new WmsShippingManagementService.ShipCommand(shippingRequestId,null,null,null)));

        long actorMembershipId = jdbc.queryForObject(
                "SELECT id FROM tenant_memberships WHERE tenant_id=? AND public_id=?",
                Long.class, fixture.tenantId(), fixture.membershipPublicId());
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND subject_public_id=? AND event_type='OUTBOUND_SHIPMENT_SHIPPED'
                  AND actor_type='TENANT_MEMBER' AND actor_membership_id=?
                  AND JSON_UNQUOTE(JSON_EXTRACT(change_payload,'$.requestId'))=?
                """, fixture.tenantId(), shipmentId, shippingActorMembershipId, shippingRequestId.toString()));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND subject_public_id=? AND event_type='PICKING_CONFIRMED'
                  AND actor_type='TENANT_MEMBER' AND actor_membership_id=?
                  AND JSON_UNQUOTE(JSON_EXTRACT(change_payload,'$.requestId'))=?
                """, fixture.tenantId(), taskId, actorMembershipId, pickingRequestId.toString()));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND event_type='PACKING_SESSION_COMPLETED'
                  AND subject_public_id=? AND actor_membership_id=? AND actor_type='TENANT_MEMBER'
                """, fixture.tenantId(), sessionId, actorMembershipId));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND event_type='OUTBOUND_SHIPMENT_RELEASED'
                  AND subject_public_id=? AND actor_membership_id=? AND actor_type='TENANT_MEMBER'
                """, fixture.tenantId(), shipmentId, actorMembershipId));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND event_type IN (
                  'OUTBOUND_SHIPMENT_CREATED','OUTBOUND_SHIPMENT_LINE_ADDED',
                  'OUTBOUND_SHIPMENT_ALLOCATED','OUTBOUND_SHIPMENT_RELEASED',
                  'PICKING_TASK_CREATED','PICKING_TASK_ASSIGNED','PICKING_TASK_STARTED',
                  'PICKING_CONFIRMED','PACKING_SESSION_CREATED','PACKING_SESSION_READY',
                  'PACKING_SESSION_ASSIGNED','PACKING_SESSION_STARTED','PACKING_PACKAGE_CREATED',
                  'PACKING_PACKAGE_LINE_ADDED','PACKING_PACKAGE_SEALED','PACKING_SESSION_COMPLETED',
                  'OUTBOUND_SHIPMENT_SHIPPED'
                ) AND operation_ref IS NULL
                """, fixture.tenantId()));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM (
                  SELECT operation_ref FROM tenant_audit_events
                  WHERE tenant_id=? AND event_type IN (
                    'OUTBOUND_SHIPMENT_CREATED','OUTBOUND_SHIPMENT_LINE_ADDED',
                    'OUTBOUND_SHIPMENT_ALLOCATED','OUTBOUND_SHIPMENT_RELEASED',
                    'PICKING_TASK_CREATED','PICKING_TASK_ASSIGNED','PICKING_TASK_STARTED',
                    'PICKING_CONFIRMED','PACKING_SESSION_CREATED','PACKING_SESSION_READY',
                    'PACKING_SESSION_ASSIGNED','PACKING_SESSION_STARTED','PACKING_PACKAGE_CREATED',
                    'PACKING_PACKAGE_LINE_ADDED','PACKING_PACKAGE_SEALED','PACKING_SESSION_COMPLETED',
                    'OUTBOUND_SHIPMENT_SHIPPED'
                  )
                  GROUP BY operation_ref HAVING COUNT(*) > 1
                ) duplicate_refs
                """, fixture.tenantId()));
    }

    @Test
    void packingPreservesPickedSerialTraceabilityAndPreventsPackingTheSameSerialTwice() {
        Fixture serialFixture=fixture("SERIAL");
        String firstSerialNumber="PACK-SERIAL-"+UUID.randomUUID();
        String secondSerialNumber="PACK-SERIAL-"+UUID.randomUUID();
        receive(serialFixture,"2.0000",List.of(firstSerialNumber,secondSerialNumber));
        List<String> serialPublicIds=jdbc.queryForList("""
                SELECT public_id FROM inventory_serials WHERE tenant_id=? ORDER BY serial_number
                """,String.class,serialFixture.tenantId());
        String shipmentId=createShipment(serialFixture);
        String lineId=addLine(serialFixture,shipmentId,"2.0000");
        shipmentService.allocate(serialFixture.principal(),shipmentId,lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                serialFixture.receivingLocationPublicId(),null,new BigDecimal("2.0000"),serialPublicIds))));
        shipmentService.release(serialFixture.principal(),shipmentId);
        String taskId=(String)pickingService.create(serialFixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-"+UUID.randomUUID().toString().substring(0,8),"NORMAL",null)).get("public_id");
        pickingService.assign(serialFixture.principal(),taskId,
                new WmsPickingManagementService.AssignPickingCommand(serialFixture.membershipPublicId()));
        pickingService.start(serialFixture.principal(),taskId);
        String staging=UUID.randomUUID().toString();
        long warehouseId=jdbc.queryForObject("SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class,serialFixture.tenantId(),serialFixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Staging','STAGING','ACTIVE')
                """,staging,serialFixture.tenantId(),warehouseId,"STG_"+UUID.randomUUID().toString().substring(0,8));
        pickingService.confirm(serialFixture.principal(),taskId,1,
                new WmsPickingManagementService.ConfirmPickingCommand(UUID.randomUUID(),
                        new BigDecimal("2.0000"),staging,serialPublicIds,null));

        String sessionId=(String)packingService.create(serialFixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-"+UUID.randomUUID().toString().substring(0,8),null)).get("public_id");
        packingService.ready(serialFixture.principal(),sessionId);
        packingService.assign(serialFixture.principal(),sessionId,
                new WmsPackingManagementService.AssignSessionCommand(serialFixture.membershipPublicId()));
        packingService.start(serialFixture.principal(),sessionId);
        String packageId=(String)packingService.createPackage(serialFixture.principal(),sessionId,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-"+UUID.randomUUID().toString().substring(0,8),"CARTON",
                        null,null,null,null,null)).get("public_id");
        packingService.addLine(serialFixture.principal(),sessionId,packageId,
                new WmsPackingManagementService.AddPackageLineCommand(UUID.randomUUID(),1,
                        BigDecimal.ONE,List.of(serialPublicIds.getFirst()),null));
        assertEquals(1,count("""
                SELECT COUNT(*) FROM packing_package_serials ps
                JOIN inventory_serials s ON s.id=ps.serial_id AND s.tenant_id=ps.tenant_id
                WHERE ps.tenant_id=? AND s.public_id=?
                """,serialFixture.tenantId(),serialPublicIds.getFirst()));
        assertThrows(IllegalStateException.class,()->packingService.addLine(serialFixture.principal(),
                sessionId,packageId,new WmsPackingManagementService.AddPackageLineCommand(
                        UUID.randomUUID(),1,BigDecimal.ONE,List.of(serialPublicIds.getFirst()),null)));
        packingService.addLine(serialFixture.principal(),sessionId,packageId,
                new WmsPackingManagementService.AddPackageLineCommand(UUID.randomUUID(),1,
                        BigDecimal.ONE,List.of(serialPublicIds.get(1)),null));
        assertEquals(2,count("SELECT COUNT(*) FROM packing_package_serials WHERE tenant_id=?",
                serialFixture.tenantId()));
        packingService.sealPackage(serialFixture.principal(),sessionId,packageId);
        assertEquals("COMPLETED",packingService.complete(serialFixture.principal(),sessionId).get("status"));
        assertEquals("PACKED",shipmentStatus(serialFixture,shipmentId));

        Map<String,Object> shipped=shippingService.ship(independentShippingPrincipal(serialFixture),shipmentId,
                new WmsShippingManagementService.ShipCommand(UUID.randomUUID(),null,null,null));
        assertEquals("SHIPPED",shipped.get("status"));
        assertEquals(2,count("""
                SELECT COUNT(*) FROM inventory_serials
                WHERE tenant_id=? AND status='SHIPPED'
                """,serialFixture.tenantId()));
    }

    @Test
    void packingRejectsForeignTenantSerialInPickedLineWithoutCreatingPackageEvidence() {
        Fixture ownTenant = fixture("SERIAL");
        String ownSerialNumber = "PACK-OWN-" + UUID.randomUUID();
        receive(ownTenant, "1.0000", List.of(ownSerialNumber));
        String ownSerialId = jdbc.queryForObject("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? AND serial_number = ?
                """, String.class, ownTenant.tenantId(), ownSerialNumber);

        Fixture foreignTenant = fixture("SERIAL");
        String foreignSerialNumber = "PACK-FOREIGN-" + UUID.randomUUID();
        receive(foreignTenant, "1.0000", List.of(foreignSerialNumber));
        String foreignSerialId = jdbc.queryForObject("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? AND serial_number = ?
                """, String.class, foreignTenant.tenantId(), foreignSerialNumber);

        String shipmentId = createShipment(ownTenant);
        String shipmentLineId = addLine(ownTenant, shipmentId, "1.0000");
        shipmentService.allocate(ownTenant.principal(), shipmentId, shipmentLineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                ownTenant.receivingLocationPublicId(), null, BigDecimal.ONE, List.of(ownSerialId)))));
        shipmentService.release(ownTenant.principal(), shipmentId);

        String taskId = (String) pickingService.create(ownTenant.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-PACK-FOREIGN-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(ownTenant.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(ownTenant.membershipPublicId()));
        pickingService.start(ownTenant.principal(), taskId);

        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id = ? AND public_id = ?",
                Long.class, ownTenant.tenantId(), ownTenant.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id, tenant_id, warehouse_id, location_code,
                  location_name, location_type, status)
                VALUES (?, ?, ?, ?, 'Packing Test Staging', 'STAGING', 'ACTIVE')
                """, staging, ownTenant.tenantId(), warehouseId,
                "STG-" + UUID.randomUUID().toString().substring(0, 8));
        pickingService.confirm(ownTenant.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), BigDecimal.ONE, staging, List.of(ownSerialId), null));

        String sessionId = (String) packingService.create(ownTenant.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-FOREIGN-" + UUID.randomUUID().toString().substring(0, 8), null))
                .get("public_id");
        packingService.ready(ownTenant.principal(), sessionId);
        packingService.assign(ownTenant.principal(), sessionId,
                new WmsPackingManagementService.AssignSessionCommand(ownTenant.membershipPublicId()));
        packingService.start(ownTenant.principal(), sessionId);
        String packageId = (String) packingService.createPackage(ownTenant.principal(), sessionId,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-FOREIGN-" + UUID.randomUUID().toString().substring(0, 8),
                        "CARTON", null, null, null, null, null)).get("public_id");

        int packageLinesBefore = count("SELECT COUNT(*) FROM packing_package_lines WHERE tenant_id = ?",
                ownTenant.tenantId());
        int packageSerialsBefore = count("SELECT COUNT(*) FROM packing_package_serials WHERE tenant_id = ?",
                ownTenant.tenantId());
        int confirmationsBefore = count("SELECT COUNT(*) FROM packing_confirmations WHERE tenant_id = ?",
                ownTenant.tenantId());
        int auditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id = ?",
                ownTenant.tenantId());

        assertThrows(IllegalArgumentException.class, () -> packingService.addLine(
                ownTenant.principal(), sessionId, packageId,
                new WmsPackingManagementService.AddPackageLineCommand(
                        UUID.randomUUID(), 1, BigDecimal.ONE, List.of(foreignSerialId),
                        "Foreign tenant serial probe")));

        assertEquals(packageLinesBefore, count(
                "SELECT COUNT(*) FROM packing_package_lines WHERE tenant_id = ?", ownTenant.tenantId()));
        assertEquals(packageSerialsBefore, count(
                "SELECT COUNT(*) FROM packing_package_serials WHERE tenant_id = ?", ownTenant.tenantId()));
        assertEquals(confirmationsBefore, count(
                "SELECT COUNT(*) FROM packing_confirmations WHERE tenant_id = ?", ownTenant.tenantId()));
        assertEquals(auditBefore, count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id = ?", ownTenant.tenantId()));
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_serials WHERE tenant_id = ? AND public_id = ?",
                foreignTenant.tenantId(), foreignSerialId));

        packingService.addLine(ownTenant.principal(), sessionId, packageId,
                new WmsPackingManagementService.AddPackageLineCommand(
                        UUID.randomUUID(), 1, BigDecimal.ONE, List.of(ownSerialId), null));
        assertEquals(packageLinesBefore + 1, count(
                "SELECT COUNT(*) FROM packing_package_lines WHERE tenant_id = ?", ownTenant.tenantId()));
        assertEquals(packageSerialsBefore + 1, count(
                "SELECT COUNT(*) FROM packing_package_serials WHERE tenant_id = ?", ownTenant.tenantId()));
    }

    @Test
    void packingSessionDetailIsTenantScopedInMySql() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);

        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);
        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject("SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Tenant Read Boundary Staging','STAGING','ACTIVE')
                """, staging, fixture.tenantId(), warehouseId, "STG_" + UUID.randomUUID().toString().substring(0, 8));
        pickingService.confirm(fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("5.0000"), staging, List.of(), null));
        String sessionId = (String) packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-" + UUID.randomUUID().toString().substring(0, 8), null)).get("public_id");

        Fixture otherTenant = fixture("NONE");

        assertEquals(1, count(
                "SELECT COUNT(*) FROM outbound_shipments WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), shipmentId));
        assertEquals(0, count(
                "SELECT COUNT(*) FROM outbound_shipments WHERE tenant_id=? AND public_id=?",
                otherTenant.tenantId(), shipmentId));
        assertThrows(WmsResourceNotFoundException.class,
                () -> shipmentService.get(otherTenant.principal(), shipmentId));
        assertEquals(1, count(
                "SELECT COUNT(*) FROM outbound_shipments WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), shipmentId));

        assertEquals(1, count(
                "SELECT COUNT(*) FROM picking_tasks WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), taskId));
        assertEquals(0, count(
                "SELECT COUNT(*) FROM picking_tasks WHERE tenant_id=? AND public_id=?",
                otherTenant.tenantId(), taskId));
        assertThrows(WmsResourceNotFoundException.class,
                () -> pickingService.get(otherTenant.principal(), taskId));
        assertEquals(1, count(
                "SELECT COUNT(*) FROM picking_tasks WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), taskId));
        assertEquals(1, count("SELECT COUNT(*) FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), sessionId));
        assertEquals(0, count("SELECT COUNT(*) FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                otherTenant.tenantId(), sessionId));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> packingService.get(otherTenant.principal(), sessionId));
        assertEquals(1, count("SELECT COUNT(*) FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), sessionId));
    }

    @Test
    void outboundShipmentAndPickingResourcesAreTenantIsolatedAcrossWorkflowServices() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);

        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");

        Fixture otherTenant = fixture("NONE");
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> shipmentService.get(otherTenant.principal(), shipmentId));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> shippingService.get(otherTenant.principal(), shipmentId));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> pickingService.get(otherTenant.principal(), taskId));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> pickingService.create(otherTenant.principal(),
                        new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                                "CROSS-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null)));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> packingService.create(otherTenant.principal(),
                        new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                                "CROSS-PACK-" + UUID.randomUUID().toString().substring(0, 8), null)));

        assertEquals("PICKING", shipmentStatus(fixture, shipmentId));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(new BigDecimal("5.0000"), reserved(fixture));
    }

    @Test
    void packingRejectsSameTenantPackageFromAnotherSessionWithoutCreatingEvidence() {
        String shipmentA = createShipment(fixture);
        String lineA = addLine(fixture, shipmentA, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentA, lineA,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentA);

        String taskA = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentA,
                        "PICK-SAME-PARENT-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskA,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskA);
        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?", Long.class,
                fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Same Parent Staging','STAGING','ACTIVE')
                """, staging, fixture.tenantId(), warehouseId,
                "STG_SAME_PARENT_" + UUID.randomUUID().toString().substring(0, 8));
        pickingService.confirm(fixture.principal(), taskA, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("5.0000"), staging, List.of(), null));

        String sessionA = (String) packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentA,
                        "PACK-SAME-A-" + UUID.randomUUID().toString().substring(0, 8), null))
                .get("public_id");
        packingService.ready(fixture.principal(), sessionA);
        packingService.assign(fixture.principal(), sessionA,
                new WmsPackingManagementService.AssignSessionCommand(fixture.membershipPublicId()));
        packingService.start(fixture.principal(), sessionA);
        String packageA = (String) packingService.createPackage(fixture.principal(), sessionA,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-SAME-A-" + UUID.randomUUID().toString().substring(0, 8), "CARTON",
                        null, null, null, null, null)).get("public_id");

        String shipmentB = createShipment(fixture);
        long shipmentBDbId = jdbc.queryForObject(
                "SELECT id FROM outbound_shipments WHERE tenant_id=? AND public_id=?",
                Long.class, fixture.tenantId(), shipmentB);
        String sessionB = UUID.randomUUID().toString();
        String packageB = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO packing_sessions(public_id,tenant_id,outbound_shipment_id,warehouse_id,
                  packing_number,status,created_by_membership_id)
                VALUES(?,?,?,?,?,'DRAFT',?)
                """, sessionB, fixture.tenantId(), shipmentBDbId, warehouseId,
                "PACK-SAME-B-" + UUID.randomUUID().toString().substring(0, 8),
                fixture.principal().membershipId());
        long sessionBDbId = jdbc.queryForObject(
                "SELECT id FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                Long.class, fixture.tenantId(), sessionB);
        jdbc.update("""
                INSERT INTO packing_packages(public_id,tenant_id,packing_session_id,outbound_shipment_id,
                  warehouse_id,package_number,package_type,status)
                VALUES(?,?,?,?,?,?,'CARTON','OPEN')
                """, packageB, fixture.tenantId(), sessionBDbId, shipmentBDbId, warehouseId,
                "BOX-SAME-B-" + UUID.randomUUID().toString().substring(0, 8));

        int packageLinesBefore = count("SELECT COUNT(*) FROM packing_package_lines WHERE tenant_id=?",
                fixture.tenantId());
        int confirmationsBefore = count("SELECT COUNT(*) FROM packing_confirmations WHERE tenant_id=?",
                fixture.tenantId());
        int auditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?",
                fixture.tenantId());
        BigDecimal onHandBefore = onHand(fixture);

        assertThrows(WmsResourceNotFoundException.class,
                () -> packingService.addLine(fixture.principal(), sessionA, packageB,
                        new WmsPackingManagementService.AddPackageLineCommand(
                                UUID.randomUUID(), 1, BigDecimal.ONE, List.of(), "Wrong same-tenant parent")));

        assertEquals(packageLinesBefore, count(
                "SELECT COUNT(*) FROM packing_package_lines WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(confirmationsBefore, count(
                "SELECT COUNT(*) FROM packing_confirmations WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(auditBefore, count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(onHandBefore, onHand(fixture));
        assertEquals("IN_PROGRESS", packingService.get(fixture.principal(), sessionA).get("status"));
        assertEquals("DRAFT", jdbc.queryForObject(
                "SELECT status FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                String.class, fixture.tenantId(), sessionB));
        assertEquals(1, count("SELECT COUNT(*) FROM packing_packages WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), packageA));
        assertEquals(1, count("SELECT COUNT(*) FROM packing_packages WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), packageB));
    }

    @Test
    void packingRejectsAnExistingForeignTenantPackageInsideAnOwnedSession() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);

        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-NESTED-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);
        String staging = UUID.randomUUID().toString();
        long ownWarehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?", Long.class,
                fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Nested Isolation Staging','STAGING','ACTIVE')
                """, staging, fixture.tenantId(), ownWarehouseId,
                "STG_NESTED_" + UUID.randomUUID().toString().substring(0, 8));
        pickingService.confirm(fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("5.0000"), staging, List.of(), null));

        String ownSessionId = (String) packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-NESTED-" + UUID.randomUUID().toString().substring(0, 8), null))
                .get("public_id");
        packingService.ready(fixture.principal(), ownSessionId);
        packingService.assign(fixture.principal(), ownSessionId,
                new WmsPackingManagementService.AssignSessionCommand(fixture.membershipPublicId()));
        packingService.start(fixture.principal(), ownSessionId);
        String ownPackageId = (String) packingService.createPackage(fixture.principal(), ownSessionId,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-NESTED-" + UUID.randomUUID().toString().substring(0, 8), "CARTON",
                        null, null, null, null, null)).get("public_id");

        Fixture otherTenant = fixture("NONE");
        String foreignShipmentId = createShipment(otherTenant);
        long foreignShipmentDbId = jdbc.queryForObject(
                "SELECT id FROM outbound_shipments WHERE tenant_id=? AND public_id=?",
                Long.class, otherTenant.tenantId(), foreignShipmentId);
        long foreignWarehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, otherTenant.tenantId(), otherTenant.warehousePublicId());
        String foreignSessionId = UUID.randomUUID().toString();
        String foreignPackageId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO packing_sessions(public_id,tenant_id,outbound_shipment_id,warehouse_id,
                  packing_number,status,created_by_membership_id)
                VALUES(?,?,?,?,?,'DRAFT',?)
                """, foreignSessionId, otherTenant.tenantId(), foreignShipmentDbId, foreignWarehouseId,
                "PACK-FOREIGN-" + UUID.randomUUID().toString().substring(0, 8),
                otherTenant.principal().membershipId());
        long foreignSessionDbId = jdbc.queryForObject(
                "SELECT id FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                Long.class, otherTenant.tenantId(), foreignSessionId);
        jdbc.update("""
                INSERT INTO packing_packages(public_id,tenant_id,packing_session_id,outbound_shipment_id,
                  warehouse_id,package_number,package_type,status)
                VALUES(?,?,?,?,?,?,'CARTON','OPEN')
                """, foreignPackageId, otherTenant.tenantId(), foreignSessionDbId, foreignShipmentDbId,
                foreignWarehouseId, "BOX-FOREIGN-" + UUID.randomUUID().toString().substring(0, 8));

        assertEquals(1, count("SELECT COUNT(*) FROM packing_packages WHERE tenant_id=? AND public_id=?",
                otherTenant.tenantId(), foreignPackageId));
        assertThrows(WmsResourceNotFoundException.class,
                () -> packingService.addLine(fixture.principal(), ownSessionId, foreignPackageId,
                        new WmsPackingManagementService.AddPackageLineCommand(
                                UUID.randomUUID(), 1, BigDecimal.ONE, List.of(), "Foreign package probe")));
        long ownSessionDbId = jdbc.queryForObject(
                "SELECT id FROM packing_sessions WHERE tenant_id=? AND public_id=?",
                Long.class, fixture.tenantId(), ownSessionId);
        assertEquals(0, count("SELECT COUNT(*) FROM packing_package_lines WHERE tenant_id=? AND packing_session_id=?",
                fixture.tenantId(), ownSessionDbId));
        assertEquals(1, count("SELECT COUNT(*) FROM packing_packages WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), ownPackageId));
    }

    @Test
    void outboundNestedLineAndLocationReferencesCannotCrossTenantBoundaries() {
        String ownShipmentId = createShipment(fixture);
        String ownLineId = addLine(fixture, ownShipmentId, "5.0000");

        Fixture otherTenant = fixture("NONE");
        receive(otherTenant, "5.0000", List.of());
        String foreignShipmentId = createShipment(otherTenant);
        String foreignLineId = addLine(otherTenant, foreignShipmentId, "5.0000");

        WmsOutboundShipmentService.AllocationCommand ownLocationAllocation =
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, BigDecimal.ONE, List.of())));

        assertThrows(WmsResourceNotFoundException.class,
                () -> shipmentService.allocate(fixture.principal(), ownShipmentId, foreignLineId,
                        ownLocationAllocation));

        WmsOutboundShipmentService.AllocationCommand foreignLocationAllocation =
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                otherTenant.receivingLocationPublicId(), null, BigDecimal.ONE, List.of())));

        assertThrows(WmsResourceNotFoundException.class,
                () -> shipmentService.allocate(fixture.principal(), ownShipmentId, ownLineId,
                        foreignLocationAllocation));

        assertEquals(BigDecimal.ZERO.setScale(4), reserved(fixture));
        assertEquals(BigDecimal.ZERO.setScale(4), reserved(otherTenant));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM outbound_shipment_allocations
                WHERE tenant_id = ? AND outbound_shipment_line_id = (
                  SELECT id FROM outbound_shipment_lines WHERE tenant_id = ? AND public_id = ?
                )
                """, fixture.tenantId(), fixture.tenantId(), ownLineId));
        assertEquals("DRAFT", shipmentStatus(fixture, ownShipmentId));
        assertEquals("DRAFT", shipmentStatus(otherTenant, foreignShipmentId));
    }

    private String createShipment(Fixture f) {
        return (String) shipmentService.create(f.principal(),
                new WmsOutboundShipmentService.CreateShipmentCommand(
                        f.warehousePublicId(), f.customerPublicId(), null,
                        "OUT-" + UUID.randomUUID().toString().substring(0, 12),
                        null, "SALES", null, null)).get("public_id");
    }

    private String addLine(Fixture f, String shipmentId, String qty) {
        return (String) shipmentService.addLine(f.principal(), shipmentId,
                new WmsOutboundShipmentService.ShipmentLineCommand(
                        f.itemPublicId(), new BigDecimal(qty), null)).get("public_id");
    }


    @Test
    void foreignTenantMembershipCannotBeAssignedToPickingOrPackingWorkflows() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);

        Fixture otherTenant = fixture("NONE");
        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-MEMBERSHIP-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");

        assertThrows(WmsResourceNotFoundException.class,
                () -> pickingService.assign(fixture.principal(), taskId,
                        new WmsPickingManagementService.AssignPickingCommand(otherTenant.membershipPublicId())));
        assertEquals("READY", pickingStatus(fixture, taskId));
        assertNull(assignedPickingMembership(fixture, taskId));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id = ? AND subject_public_id = ?
                  AND event_type = 'PICKING_TASK_ASSIGNED'
                """, fixture.tenantId(), taskId));

        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);
        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Membership Isolation Staging','STAGING','ACTIVE')
                """, staging, fixture.tenantId(), warehouseId,
                "STG_MEMBERSHIP_" + UUID.randomUUID().toString().substring(0, 8));
        pickingService.confirm(fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("5.0000"), staging, List.of(), null));

        String sessionId = (String) packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-MEMBERSHIP-" + UUID.randomUUID().toString().substring(0, 8), null))
                .get("public_id");
        packingService.ready(fixture.principal(), sessionId);

        assertThrows(WmsResourceNotFoundException.class,
                () -> packingService.assign(fixture.principal(), sessionId,
                        new WmsPackingManagementService.AssignSessionCommand(otherTenant.membershipPublicId())));
        assertEquals("READY", packingStatus(fixture, sessionId));
        assertNull(assignedPackingMembership(fixture, sessionId));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id = ? AND subject_public_id = ?
                  AND event_type = 'PACKING_SESSION_ASSIGNED'
                """, fixture.tenantId(), sessionId));
    }

    private String pickingStatus(Fixture f, String taskPublicId) {
        return jdbc.queryForObject("""
                SELECT status FROM picking_tasks WHERE tenant_id = ? AND public_id = ?
                """, String.class, f.tenantId(), taskPublicId);
    }

    private Long assignedPickingMembership(Fixture f, String taskPublicId) {
        return jdbc.queryForObject("""
                SELECT assigned_to_membership_id FROM picking_tasks
                WHERE tenant_id = ? AND public_id = ?
                """, Long.class, f.tenantId(), taskPublicId);
    }

    private String packingStatus(Fixture f, String sessionPublicId) {
        return jdbc.queryForObject("""
                SELECT status FROM packing_sessions WHERE tenant_id = ? AND public_id = ?
                """, String.class, f.tenantId(), sessionPublicId);
    }

    private Long assignedPackingMembership(Fixture f, String sessionPublicId) {
        return jdbc.queryForObject("""
                SELECT assigned_to_membership_id FROM packing_sessions
                WHERE tenant_id = ? AND public_id = ?
                """, Long.class, f.tenantId(), sessionPublicId);
    }

    @Test
    void duplicatePickingAndPackingRequestIdsCannotRepeatWorkflowEffects() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);
        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-REPLAY-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);

        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?", Long.class,
                fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Replay Staging','STAGING','ACTIVE')
                """, staging, fixture.tenantId(), warehouseId, "STG_REPLAY_" + UUID.randomUUID().toString().substring(0, 6));

        UUID pickingRequestId = UUID.randomUUID();
        WmsPickingManagementService.ConfirmPickingCommand partialPick =
                new WmsPickingManagementService.ConfirmPickingCommand(
                        pickingRequestId, new BigDecimal("2.0000"), staging, List.of(), "Partial pick replay");
        pickingService.confirm(fixture.principal(), taskId, 1, partialPick);
        int ledgerAfterFirstPick = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId());
        assertThrows(IllegalStateException.class, () -> pickingService.confirm(fixture.principal(), taskId, 1, partialPick));
        assertEquals(ledgerAfterFirstPick, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(new BigDecimal("2.0000"), jdbc.queryForObject("""
                SELECT picked_qty FROM picking_task_lines
                WHERE tenant_id=? AND picking_task_id=(SELECT id FROM picking_tasks WHERE tenant_id=? AND public_id=?)
                """, BigDecimal.class, fixture.tenantId(), fixture.tenantId(), taskId));

        pickingService.confirm(fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("3.0000"), staging, List.of(), "Finish pick"));

        String sessionId = (String) packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-REPLAY-" + UUID.randomUUID().toString().substring(0, 8), null)).get("public_id");
        packingService.ready(fixture.principal(), sessionId);
        packingService.assign(fixture.principal(), sessionId,
                new WmsPackingManagementService.AssignSessionCommand(fixture.membershipPublicId()));
        packingService.start(fixture.principal(), sessionId);
        String packageId = (String) packingService.createPackage(fixture.principal(), sessionId,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-REPLAY-" + UUID.randomUUID().toString().substring(0, 8), "CARTON",
                        null, null, null, null, null)).get("public_id");

        UUID packingRequestId = UUID.randomUUID();
        WmsPackingManagementService.AddPackageLineCommand packageLine =
                new WmsPackingManagementService.AddPackageLineCommand(
                        packingRequestId, 1, BigDecimal.ONE, List.of(), "Packing replay");
        packingService.addLine(fixture.principal(), sessionId, packageId, packageLine);
        int packageLinesAfterFirst = count("""
                SELECT COUNT(*) FROM packing_package_lines
                WHERE tenant_id=? AND packing_session_id=(
                  SELECT id FROM packing_sessions WHERE tenant_id=? AND public_id=?
                )
                """, fixture.tenantId(), fixture.tenantId(), sessionId);
        assertThrows(IllegalStateException.class,
                () -> packingService.addLine(fixture.principal(), sessionId, packageId, packageLine));
        assertEquals(packageLinesAfterFirst, count("""
                SELECT COUNT(*) FROM packing_package_lines
                WHERE tenant_id=? AND packing_session_id=(
                  SELECT id FROM packing_sessions WHERE tenant_id=? AND public_id=?
                )
                """, fixture.tenantId(), fixture.tenantId(), sessionId));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM packing_confirmations
                WHERE tenant_id=? AND request_id=?
                """, fixture.tenantId(), packingRequestId.toString()));
    }

    @Test
    void shippingAuditFailureRollsBackFinalIssueAndShipmentTransition() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));
        shipmentService.release(fixture.principal(), shipmentId);
        String taskId = (String) pickingService.create(fixture.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-ROLLBACK-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(fixture.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(fixture.membershipPublicId()));
        pickingService.start(fixture.principal(), taskId);
        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?", Long.class,
                fixture.tenantId(), fixture.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Rollback Staging','STAGING','ACTIVE')
                """, staging, fixture.tenantId(), warehouseId, "STG_ROLLBACK_" + UUID.randomUUID().toString().substring(0, 6));
        pickingService.confirm(fixture.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(
                        UUID.randomUUID(), new BigDecimal("5.0000"), staging, List.of(), null));

        String sessionId = (String) packingService.create(fixture.principal(),
                new WmsPackingManagementService.CreateSessionCommand(shipmentId,
                        "PACK-ROLLBACK-" + UUID.randomUUID().toString().substring(0, 8), null)).get("public_id");
        packingService.ready(fixture.principal(), sessionId);
        packingService.assign(fixture.principal(), sessionId,
                new WmsPackingManagementService.AssignSessionCommand(fixture.membershipPublicId()));
        packingService.start(fixture.principal(), sessionId);
        String packageId = (String) packingService.createPackage(fixture.principal(), sessionId,
                new WmsPackingManagementService.CreatePackageCommand(
                        "BOX-ROLLBACK-" + UUID.randomUUID().toString().substring(0, 8), "CARTON",
                        null, null, null, null, null)).get("public_id");
        packingService.addLine(fixture.principal(), sessionId, packageId,
                new WmsPackingManagementService.AddPackageLineCommand(
                        UUID.randomUUID(), 1, new BigDecimal("5.0000"), List.of(), null));
        packingService.sealPackage(fixture.principal(), sessionId, packageId);
        packingService.complete(fixture.principal(), sessionId);

        int ledgerBeforeShipping = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId());
        jdbc.execute("ALTER TABLE tenant_audit_events "
                + "ADD CONSTRAINT chk_test_block_outbound_ship_audit "
                + "CHECK (event_type <> 'OUTBOUND_SHIPMENT_SHIPPED' OR subject_public_id <> '"
                + shipmentId + "')");
        try {
            assertThrows(org.springframework.jdbc.UncategorizedSQLException.class, () -> shippingService.ship(independentShippingPrincipal(fixture), shipmentId,
                    new WmsShippingManagementService.ShipCommand(UUID.randomUUID(), null, "ROLLBACK-TRACK", null)));
        } finally {
            jdbc.execute("ALTER TABLE tenant_audit_events DROP CHECK chk_test_block_outbound_ship_audit");
        }

        assertEquals("PACKED", shipmentStatus(fixture, shipmentId));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(ledgerBeforeShipping, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(0, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=? AND movement_type='ISSUE'",
                fixture.tenantId()));
    }

    @Test
    void interWarehouseTransferDispatchesAndReceivesPartialGoodDamagedAndShortQuantities() {
        Destination destination = destination(fixture);
        String transferId = createTransfer(fixture, destination, "5.0000", List.of());
        String allocationId = allocationPublicId(fixture, transferId);
        transferService.release(fixture.principal(), transferId, UUID.randomUUID());

        transferService.dispatch(fixture.principal(), transferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationId, new BigDecimal("4.0000"), List.of())), null));
        assertEquals(new BigDecimal("1.0000"), balanceAt(fixture, fixture.warehousePublicId(),
                fixture.receivingLocationPublicId(), "AVAILABLE"));
        assertEquals(BigDecimal.ZERO.setScale(4), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));

        transferService.receive(independentShippingPrincipal(fixture), transferId,
                new WmsInterWarehouseTransferService.ReceiveCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(allocationId,
                                new BigDecimal("2.0000"), new BigDecimal("1.0000"),
                                new BigDecimal("1.0000"), List.of(), List.of(), List.of())), null));
        assertEquals(new BigDecimal("2.0000"), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));
        assertEquals(new BigDecimal("1.0000"), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "DAMAGED"));
        assertEquals("IN_TRANSIT", transferStatus(fixture, transferId));

        transferService.dispatch(fixture.principal(), transferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationId, new BigDecimal("1.0000"), List.of())), null));
        transferService.receive(independentShippingPrincipal(fixture), transferId,
                new WmsInterWarehouseTransferService.ReceiveCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(allocationId,
                                new BigDecimal("1.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                                List.of(), List.of(), List.of())), null));
        assertEquals("RECEIVED", transferStatus(fixture, transferId));
        assertEquals(new BigDecimal("3.0000"), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));
        assertEquals(2, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=? AND movement_type='TRANSFER_DISPATCH'",
                fixture.tenantId()));
        assertEquals(3, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=? AND movement_type='TRANSFER_RECEIPT'",
                fixture.tenantId()));
    }

    @Test
    void duplicateDispatchAndReceiptRequestIdsCannotMoveTransferStockTwice() {
        Destination destination = destination(fixture);
        String transferId = createTransfer(fixture, destination, "5.0000", List.of());
        String allocationId = allocationPublicId(fixture, transferId);
        transferService.release(fixture.principal(), transferId, UUID.randomUUID());

        UUID dispatchRequestId = UUID.randomUUID();
        WmsInterWarehouseTransferService.DispatchCommand dispatch =
                new WmsInterWarehouseTransferService.DispatchCommand(dispatchRequestId,
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationId, new BigDecimal("4.0000"), List.of())), null);
        transferService.dispatch(fixture.principal(), transferId, dispatch);
        assertEquals(new BigDecimal("1.0000"), balanceAt(fixture, fixture.warehousePublicId(),
                fixture.receivingLocationPublicId(), "AVAILABLE"));
        assertThrows(IllegalStateException.class,
                () -> transferService.dispatch(fixture.principal(), transferId, dispatch));
        assertEquals(new BigDecimal("1.0000"), balanceAt(fixture, fixture.warehousePublicId(),
                fixture.receivingLocationPublicId(), "AVAILABLE"));
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=? AND movement_type='TRANSFER_DISPATCH'",
                fixture.tenantId()));

        UUID receiveRequestId = UUID.randomUUID();
        WmsInterWarehouseTransferService.ReceiveCommand receive =
                new WmsInterWarehouseTransferService.ReceiveCommand(receiveRequestId,
                        List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(allocationId,
                                new BigDecimal("2.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                                List.of(), List.of(), List.of())), null);
        WmsAuthenticatedPrincipal receiver = independentShippingPrincipal(fixture);
        transferService.receive(receiver, transferId, receive);
        assertEquals(new BigDecimal("2.0000"), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));
        assertThrows(IllegalStateException.class,
                () -> transferService.receive(receiver, transferId, receive));
        assertEquals(new BigDecimal("2.0000"), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));
        assertEquals(1, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=? AND movement_type='TRANSFER_RECEIPT'",
                fixture.tenantId()));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND subject_public_id=? AND event_type='WMS_STOCK_TRANSFER_UPDATED'
                  AND operation_ref=? AND actor_type='TENANT_MEMBER'
                """, fixture.tenantId(), transferId, dispatchRequestId.toString()));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id=? AND subject_public_id=? AND event_type='WMS_STOCK_TRANSFER_UPDATED'
                  AND operation_ref=? AND actor_type='TENANT_MEMBER'
                """, fixture.tenantId(), transferId, receiveRequestId.toString()));
        assertEquals("IN_TRANSIT", transferStatus(fixture, transferId));
    }

    @Test
    void serialTransferPreservesIdentityAcrossTransitAndReconcilesDamagedAndLostSerials() {
        Fixture serialFixture = fixture("SERIAL");
        List<String> serialNumbers = List.of("TR-" + UUID.randomUUID(), "TR-" + UUID.randomUUID(), "TR-" + UUID.randomUUID());
        receive(serialFixture, "3.0000", serialNumbers);
        List<String> serialIds = jdbc.queryForList("SELECT public_id FROM inventory_serials WHERE tenant_id=? ORDER BY serial_number",
                String.class, serialFixture.tenantId());
        Destination destination = destination(serialFixture);
        String transferId = createTransfer(serialFixture, destination, "3.0000", serialIds);
        String allocationId = allocationPublicId(serialFixture, transferId);
        transferService.release(serialFixture.principal(), transferId, UUID.randomUUID());
        transferService.dispatch(serialFixture.principal(), transferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationId, new BigDecimal("3.0000"), serialIds)), null));

        assertEquals(3, count("SELECT COUNT(*) FROM inventory_serials WHERE tenant_id=? AND status='IN_TRANSIT' AND current_warehouse_id IS NULL AND current_location_id IS NULL",
                serialFixture.tenantId()));
        transferService.receive(independentShippingPrincipal(serialFixture), transferId,
                new WmsInterWarehouseTransferService.ReceiveCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(allocationId,
                                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                                List.of(serialIds.get(0)), List.of(serialIds.get(1)), List.of(serialIds.get(2)))), null));

        assertEquals("RECEIVED", transferStatus(serialFixture, transferId));
        assertEquals("AVAILABLE", serialStatus(serialFixture, serialIds.get(0)));
        assertEquals("DAMAGED", serialStatus(serialFixture, serialIds.get(1)));
        assertEquals("LOST", serialStatus(serialFixture, serialIds.get(2)));
        assertEquals(destination.warehousePublicId(), serialWarehouse(serialFixture, serialIds.get(0)));
        assertEquals(destination.locationPublicId(), serialLocation(serialFixture, serialIds.get(0)));
        assertNull(serialWarehouse(serialFixture, serialIds.get(2)));
    }

    @Test
    void transferReceiptRejectsForeignTenantSerialWithoutChangingEitherTenant() {
        Fixture own = fixture("SERIAL");
        Fixture foreign = fixture("SERIAL");
        String ownSerialNumber = "OWN-RECEIPT-" + UUID.randomUUID();
        String foreignSerialNumber = "FOREIGN-RECEIPT-" + UUID.randomUUID();
        receive(own, "1.0000", List.of(ownSerialNumber));
        receive(foreign, "1.0000", List.of(foreignSerialNumber));
        String ownSerialId = jdbc.queryForObject(
                "SELECT public_id FROM inventory_serials WHERE tenant_id=? AND serial_number=?",
                String.class, own.tenantId(), ownSerialNumber);
        String foreignSerialId = jdbc.queryForObject(
                "SELECT public_id FROM inventory_serials WHERE tenant_id=? AND serial_number=?",
                String.class, foreign.tenantId(), foreignSerialNumber);
        Destination destination = destination(own);
        String transferId = createTransfer(own, destination, "1.0000", List.of(ownSerialId));
        String allocationId = allocationPublicId(own, transferId);
        transferService.release(own.principal(), transferId, UUID.randomUUID());
        transferService.dispatch(own.principal(), transferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationId, BigDecimal.ONE, List.of(ownSerialId))), null));
        int ownLedgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", own.tenantId());
        int foreignLedgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", foreign.tenantId());
        int ownAuditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", own.tenantId());
        WmsAuthenticatedPrincipal receiver = independentReceivingPrincipal(own);

        assertThrows(IllegalArgumentException.class,
                () -> transferService.receive(receiver, transferId,
                        new WmsInterWarehouseTransferService.ReceiveCommand(UUID.randomUUID(),
                                List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(
                                        allocationId, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                                        List.of(foreignSerialId), List.of(), List.of())), null)));

        assertEquals("IN_TRANSIT", transferStatus(own, transferId));
        assertEquals("IN_TRANSIT", serialStatus(own, ownSerialId));
        assertEquals("AVAILABLE", serialStatus(foreign, foreignSerialId));
        assertEquals(BigDecimal.ZERO.setScale(4), balanceAt(own, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));
        assertEquals(ownLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", own.tenantId()));
        assertEquals(foreignLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", foreign.tenantId()));
        assertEquals(ownAuditBefore, count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?",
                own.tenantId()));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM stock_transfer_allocations
                WHERE tenant_id=? AND id=(SELECT a.id FROM stock_transfer_allocations a
                  JOIN stock_transfer_lines l ON l.id=a.stock_transfer_line_id AND l.tenant_id=a.tenant_id
                  JOIN stock_transfers t ON t.id=l.stock_transfer_id AND l.tenant_id=t.tenant_id
                  WHERE t.tenant_id=? AND t.public_id=?) AND received_qty>0
                """, own.tenantId(), own.tenantId(), transferId));
    }

    @Test
    void transferReceiptRejectsForeignTenantPrincipalWithoutChangingTransfer() {
        Destination destination = destination(fixture);
        String transferId = createTransfer(fixture, destination, "1.0000", List.of());
        String allocationId = allocationPublicId(fixture, transferId);
        transferService.release(fixture.principal(), transferId, UUID.randomUUID());
        transferService.dispatch(fixture.principal(), transferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationId, BigDecimal.ONE, List.of())), null));
        Fixture otherTenant = fixture("NONE");
        int ledgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId());
        int auditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", fixture.tenantId());

        assertThrows(WmsResourceNotFoundException.class,
                () -> transferService.receive(otherTenant.principal(), transferId,
                        new WmsInterWarehouseTransferService.ReceiveCommand(UUID.randomUUID(),
                                List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(
                                        allocationId, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                                        List.of(), List.of(), List.of())), null)));

        assertEquals("IN_TRANSIT", transferStatus(fixture, transferId));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM stock_transfer_allocations
                WHERE tenant_id=? AND id=(SELECT a.id FROM stock_transfer_allocations a
                  JOIN stock_transfer_lines l ON l.id=a.stock_transfer_line_id AND l.tenant_id=a.tenant_id
                  JOIN stock_transfers t ON t.id=l.stock_transfer_id AND l.tenant_id=t.tenant_id
                  WHERE t.tenant_id=? AND t.public_id=?) AND received_qty>0
                """, fixture.tenantId(), fixture.tenantId(), transferId));
        assertEquals(BigDecimal.ZERO.setScale(4), balanceAt(fixture, destination.warehousePublicId(),
                destination.locationPublicId(), "AVAILABLE"));
        assertEquals(ledgerBefore, count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(auditBefore, count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", fixture.tenantId()));
    }

    @Test
    void transferDispatchRejectsForeignTenantAllocationWithoutStockOrLedgerSideEffects() {
        Destination ownDestination = destination(fixture);
        String ownTransfer = createTransfer(fixture, ownDestination, "5.0000", List.of());
        Fixture foreign = fixture("NONE");
        Destination foreignDestination = destination(foreign);
        String foreignTransfer = createTransfer(foreign, foreignDestination, "5.0000", List.of());

        transferService.release(fixture.principal(), ownTransfer, UUID.randomUUID());
        String foreignAllocation = allocationPublicId(foreign, foreignTransfer);
        int ledgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId());
        BigDecimal onHandBefore = onHand(fixture);

        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> transferService.dispatch(fixture.principal(), ownTransfer,
                        new WmsInterWarehouseTransferService.DispatchCommand(
                                UUID.randomUUID(),
                                List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                        foreignAllocation, BigDecimal.ONE, List.of())),
                                null)));

        assertEquals("RELEASED", transferStatus(fixture, ownTransfer));
        assertEquals(onHandBefore, onHand(fixture));
        assertEquals(ledgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", fixture.tenantId()));
        assertEquals("DRAFT", transferStatus(foreign, foreignTransfer));

        transferService.dispatch(fixture.principal(), ownTransfer,
                new WmsInterWarehouseTransferService.DispatchCommand(
                        UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationPublicId(fixture, ownTransfer), BigDecimal.ONE, List.of())),
                        null));
        assertEquals("IN_TRANSIT", transferStatus(fixture, ownTransfer));
        assertEquals(onHandBefore.subtract(BigDecimal.ONE), onHand(fixture));
    }


    @Test
    void transferDispatchRejectsAllocationOwnedByAnotherTransferInSameTenant() {
        Destination firstDestination = destination(fixture);
        Destination secondDestination = destination(fixture);
        String firstTransfer = createTransfer(fixture, firstDestination, "5.0000", List.of());
        String secondTransfer = createTransfer(fixture, secondDestination, "5.0000", List.of());
        transferService.release(fixture.principal(), firstTransfer, UUID.randomUUID());

        String secondAllocation = allocationPublicId(fixture, secondTransfer);
        int ledgerBefore = count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id = ?", fixture.tenantId());
        BigDecimal onHandBefore = onHand(fixture);

        assertThrows(WmsResourceNotFoundException.class,
                () -> transferService.dispatch(fixture.principal(), firstTransfer,
                        new WmsInterWarehouseTransferService.DispatchCommand(
                                UUID.randomUUID(),
                                List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                        secondAllocation, BigDecimal.ONE, List.of())),
                                null)));

        assertEquals("RELEASED", transferStatus(fixture, firstTransfer));
        assertEquals("DRAFT", transferStatus(fixture, secondTransfer));
        assertEquals(onHandBefore, onHand(fixture));
        assertEquals(ledgerBefore, count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id = ?", fixture.tenantId()));

        transferService.dispatch(fixture.principal(), firstTransfer,
                new WmsInterWarehouseTransferService.DispatchCommand(
                        UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationPublicId(fixture, firstTransfer), new BigDecimal("5.0000"), List.of())),
                        null));
        assertEquals("IN_TRANSIT", transferStatus(fixture, firstTransfer));
        assertEquals(onHandBefore.subtract(new BigDecimal("5.0000")), onHand(fixture));
    }

    @Test
    void transferDispatchRejectsForeignTenantSerialWithoutStockOrLedgerSideEffects() {
        Fixture own = fixture("SERIAL");
        Fixture foreign = fixture("SERIAL");
        String ownSerialNumber = "OWN-DISPATCH-" + UUID.randomUUID();
        String foreignSerialNumber = "FOREIGN-DISPATCH-" + UUID.randomUUID();
        receive(own, "1.0000", List.of(ownSerialNumber));
        receive(foreign, "1.0000", List.of(foreignSerialNumber));
        String ownSerialId = jdbc.queryForObject(
                "SELECT public_id FROM inventory_serials WHERE tenant_id=? AND serial_number=?",
                String.class, own.tenantId(), ownSerialNumber);
        String foreignSerialId = jdbc.queryForObject(
                "SELECT public_id FROM inventory_serials WHERE tenant_id=? AND serial_number=?",
                String.class, foreign.tenantId(), foreignSerialNumber);
        Destination destination = destination(own);
        String transferId = createTransfer(own, destination, "1.0000", List.of(ownSerialId));
        String allocationId = allocationPublicId(own, transferId);
        transferService.release(own.principal(), transferId, UUID.randomUUID());
        int ownLedgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", own.tenantId());
        int foreignLedgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", foreign.tenantId());
        int ownAuditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", own.tenantId());

        assertThrows(IllegalArgumentException.class,
                () -> transferService.dispatch(own.principal(), transferId,
                        new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                                List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                        allocationId, BigDecimal.ONE, List.of(foreignSerialId))), null)));

        assertEquals("RELEASED", transferStatus(own, transferId));
        assertEquals("AVAILABLE", serialStatus(own, ownSerialId));
        assertEquals("AVAILABLE", serialStatus(foreign, foreignSerialId));
        assertEquals(ownLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", own.tenantId()));
        assertEquals(foreignLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", foreign.tenantId()));
        assertEquals(ownAuditBefore, count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?",
                own.tenantId()));
    }

    @Test
    void transferReceiptRejectsForeignTenantAllocationWithoutChangingEitherTransfer() {
        Fixture own = fixture("NONE");
        Fixture foreign = fixture("NONE");
        receive(own, "1.0000", List.of());
        receive(foreign, "1.0000", List.of());
        Destination ownDestination = destination(own);
        Destination foreignDestination = destination(foreign);
        String ownTransferId = createTransfer(own, ownDestination, "1.0000", List.of());
        String foreignTransferId = createTransfer(foreign, foreignDestination, "1.0000", List.of());
        String ownAllocationId = allocationPublicId(own, ownTransferId);
        String foreignAllocationId = allocationPublicId(foreign, foreignTransferId);
        transferService.release(own.principal(), ownTransferId, UUID.randomUUID());
        transferService.release(foreign.principal(), foreignTransferId, UUID.randomUUID());
        transferService.dispatch(own.principal(), ownTransferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                ownAllocationId, BigDecimal.ONE, List.of())), null));
        transferService.dispatch(foreign.principal(), foreignTransferId,
                new WmsInterWarehouseTransferService.DispatchCommand(UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                foreignAllocationId, BigDecimal.ONE, List.of())), null));
        int ownLedgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", own.tenantId());
        int foreignLedgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", foreign.tenantId());
        int ownAuditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", own.tenantId());
        int foreignAuditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", foreign.tenantId());
        WmsAuthenticatedPrincipal receiver = independentReceivingPrincipal(own);

        assertThrows(WmsResourceNotFoundException.class,
                () -> transferService.receive(receiver, ownTransferId,
                        new WmsInterWarehouseTransferService.ReceiveCommand(UUID.randomUUID(),
                                List.of(new WmsInterWarehouseTransferService.ReceiveAllocation(
                                        foreignAllocationId, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                                        List.of(), List.of(), List.of())), null)));

        assertEquals("IN_TRANSIT", transferStatus(own, ownTransferId));
        assertEquals("IN_TRANSIT", transferStatus(foreign, foreignTransferId));
        assertEquals(BigDecimal.ZERO.setScale(4), balanceAt(own, ownDestination.warehousePublicId(),
                ownDestination.locationPublicId(), "AVAILABLE"));
        assertEquals(BigDecimal.ZERO.setScale(4), balanceAt(foreign, foreignDestination.warehousePublicId(),
                foreignDestination.locationPublicId(), "AVAILABLE"));
        assertEquals(ownLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", own.tenantId()));
        assertEquals(foreignLedgerBefore,
                count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", foreign.tenantId()));
        assertEquals(ownAuditBefore,
                count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", own.tenantId()));
        assertEquals(foreignAuditBefore,
                count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", foreign.tenantId()));
        assertEquals(0, count("SELECT COUNT(*) FROM stock_transfer_allocations WHERE tenant_id=? AND public_id=? AND received_qty>0",
                own.tenantId(), ownAllocationId));
        assertEquals(0, count("SELECT COUNT(*) FROM stock_transfer_allocations WHERE tenant_id=? AND public_id=? AND received_qty>0",
                foreign.tenantId(), foreignAllocationId));
    }

    @Test
    void interWarehouseTransfersAreIsolatedAcrossTenantsForReadAndCreation() {
        Destination destination = destination(fixture);
        String transferId = createTransfer(fixture, destination, "5.0000", List.of());

        Fixture otherTenant = fixture("NONE");

        assertTrue(transferService.list(fixture.principal()).stream()
                .anyMatch(row -> transferId.equals(row.get("public_id"))));
        assertFalse(transferService.list(otherTenant.principal()).stream()
                .anyMatch(row -> transferId.equals(row.get("public_id"))));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> transferService.get(otherTenant.principal(), transferId));

        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class, () ->
                transferService.create(
                        otherTenant.principal(),
                        new WmsInterWarehouseTransferService.TransferCommand(
                                UUID.randomUUID(), fixture.warehousePublicId(), destination.warehousePublicId(),
                                "CROSS-" + UUID.randomUUID().toString().substring(0, 8), null, "STANDARD",
                                null, null,
                                List.of(
                                        new WmsInterWarehouseTransferService.LineCommand(
                                                otherTenant.itemPublicId(), new BigDecimal("1.0000"), null,
                                                List.of(
                                                        new WmsInterWarehouseTransferService.AllocationCommand(
                                                                otherTenant.receivingLocationPublicId(),
                                                                destination.locationPublicId(), null,
                                                                new BigDecimal("1.0000"), List.of())
                                                )
                                        )
                                )
                        )
                )
        );
        assertEquals(0, count("""
                SELECT COUNT(*) FROM stock_transfers
                WHERE tenant_id=? AND document_number LIKE 'CROSS-%'
                """, otherTenant.tenantId()));

        jdbc.update("""
                DELETE rp FROM role_permissions rp
                JOIN permissions p ON p.id=rp.permission_id
                JOIN membership_roles mr ON mr.role_id=rp.role_id
                WHERE mr.tenant_id=? AND mr.membership_id=? AND p.permission_code='WMS_TRANSFER_DISPATCH'
                """, fixture.tenantId(), fixture.principal().membershipId());
        assertThrows(AccessDeniedException.class, () -> transferService.dispatch(
                fixture.principal(), transferId,
                new WmsInterWarehouseTransferService.DispatchCommand(
                        UUID.randomUUID(),
                        List.of(new WmsInterWarehouseTransferService.DispatchAllocation(
                                allocationPublicId(fixture, transferId), BigDecimal.ONE, List.of())),
                        null)));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals("DRAFT", transferStatus(fixture, transferId));
    }

    private String createTransfer(Fixture f, Destination d, String qty, List<String> serialIds) {
        String id = (String) transferService.create(f.principal(),
                new WmsInterWarehouseTransferService.TransferCommand(UUID.randomUUID(),
                        f.warehousePublicId(), d.warehousePublicId(), "TR-" + UUID.randomUUID().toString().substring(0,12),
                        null, "STANDARD", null, null,
                        List.of(new WmsInterWarehouseTransferService.LineCommand(
                                f.itemPublicId(), new BigDecimal(qty), null,
                                List.of(new WmsInterWarehouseTransferService.AllocationCommand(
                                        f.receivingLocationPublicId(), d.locationPublicId(), null,
                                        new BigDecimal(qty), serialIds)))))).get("public_id");
        return id;
    }

    private Destination destination(Fixture f) {
        String warehouse = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO warehouses(public_id,tenant_id,warehouse_code,warehouse_name,status) VALUES(?,?,?,?,'ACTIVE')",
                warehouse, f.tenantId(), "DST_" + UUID.randomUUID().toString().substring(0,8), "Transfer Destination");
        long warehouseId = jdbc.queryForObject("SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, f.tenantId(), warehouse);
        String location = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,location_name,location_type,status)
                VALUES(?,?,?,?,'Destination Storage','STORAGE','ACTIVE')
                """, location, f.tenantId(), warehouseId, "DST_" + UUID.randomUUID().toString().substring(0,8));
        return new Destination(warehouse, location);
    }

    private String allocationPublicId(Fixture f, String transferId) {
        return jdbc.queryForObject("""
                SELECT a.public_id FROM stock_transfer_allocations a
                JOIN stock_transfer_lines l ON l.id=a.stock_transfer_line_id AND l.tenant_id=a.tenant_id
                JOIN stock_transfers t ON t.id=l.stock_transfer_id AND t.tenant_id=l.tenant_id
                WHERE t.tenant_id=? AND t.public_id=?
                """, String.class, f.tenantId(), transferId);
    }

    private String transferStatus(Fixture f, String transferId) {
        return jdbc.queryForObject("SELECT status FROM stock_transfers WHERE tenant_id=? AND public_id=?",
                String.class, f.tenantId(), transferId);
    }

    private BigDecimal balanceAt(Fixture f,String warehousePublicId,String locationPublicId,String status) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(b.on_hand_qty),0.0000)
                FROM inventory_balances b
                JOIN warehouses w ON w.id=b.warehouse_id AND w.tenant_id=b.tenant_id
                JOIN warehouse_locations l ON l.id=b.location_id AND l.warehouse_id=b.warehouse_id AND l.tenant_id=b.tenant_id
                JOIN items i ON i.id=b.item_id AND i.tenant_id=b.tenant_id
                WHERE b.tenant_id=? AND w.public_id=? AND l.public_id=? AND i.public_id=? AND b.stock_status=?
                """, BigDecimal.class, f.tenantId(), warehousePublicId, locationPublicId, f.itemPublicId(), status);
    }

    private String serialStatus(Fixture f,String serialPublicId) {
        return jdbc.queryForObject("SELECT status FROM inventory_serials WHERE tenant_id=? AND public_id=?",
                String.class, f.tenantId(), serialPublicId);
    }

    private String serialWarehouse(Fixture f,String serialPublicId) {
        return jdbc.queryForObject("""
                SELECT w.public_id FROM inventory_serials s LEFT JOIN warehouses w
                  ON w.id=s.current_warehouse_id AND w.tenant_id=s.tenant_id
                WHERE s.tenant_id=? AND s.public_id=?
                """, String.class, f.tenantId(), serialPublicId);
    }

    private String serialLocation(Fixture f,String serialPublicId) {
        return jdbc.queryForObject("""
                SELECT l.public_id FROM inventory_serials s LEFT JOIN warehouse_locations l
                  ON l.id=s.current_location_id AND l.warehouse_id=s.current_warehouse_id AND l.tenant_id=s.tenant_id
                WHERE s.tenant_id=? AND s.public_id=?
                """, String.class, f.tenantId(), serialPublicId);
    }

    private record Destination(String warehousePublicId,String locationPublicId) {}

    private WmsAuthenticatedPrincipal independentReceivingPrincipal(Fixture fixture) {
        String userPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO users (public_id, email, password_hash, full_name, status)
                VALUES (?, ?, 'test-hash-not-used', 'Independent Receiving User', 'ACTIVE')
                """, userPublicId, "outbound-independent-" + UUID.randomUUID() + "@example.test");
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id = ?",
                Long.class, userPublicId);
        String membershipPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO tenant_memberships (public_id, tenant_id, user_id, status, joined_at)
                VALUES (?, ?, ?, 'ACTIVE', UTC_TIMESTAMP(6))
                """, membershipPublicId, fixture.tenantId(), userId);
        long membershipId = jdbc.queryForObject("SELECT id FROM tenant_memberships WHERE public_id = ?",
                Long.class, membershipPublicId);
        long roleId = jdbc.queryForObject("""
                SELECT role_id FROM membership_roles
                WHERE tenant_id = ? AND membership_id = ? ORDER BY role_id LIMIT 1
                """, Long.class, fixture.tenantId(), fixture.principal().membershipId());
        jdbc.update("INSERT INTO membership_roles (tenant_id, membership_id, role_id) VALUES (?, ?, ?)",
                fixture.tenantId(), membershipId, roleId);
        String tenantPublicId = jdbc.queryForObject(
                "SELECT public_id FROM tenants WHERE id = ?", String.class, fixture.tenantId());
        return new WmsAuthenticatedPrincipal(userPublicId, fixture.tenantId(), tenantPublicId,
                membershipId, membershipPublicId, Set.of());
    }

    private void receive(Fixture f, String qty, List<String> serialNumbers) {
        String receiptId = (String) inboundService.create(f.principal(),
                new WmsInboundReceivingService.ReceiptCommand(
                        f.warehousePublicId(), f.supplierPublicId(), null, f.receivingLocationPublicId(),
                        "IN-" + UUID.randomUUID().toString().substring(0, 12),
                        null, "PURCHASE", null, null)).get("public_id");
        String lineId = (String) inboundService.addLine(f.principal(), receiptId,
                new WmsInboundReceivingService.ReceiptLineCommand(
                        f.itemPublicId(), new BigDecimal(qty), null)).get("public_id");
        List<WmsInboundReceivingService.SerialReceipt> serials = serialNumbers.stream()
                .map(value -> new WmsInboundReceivingService.SerialReceipt(value, null)).toList();
        inboundService.post(independentReceivingPrincipal(f), receiptId,
                new WmsInboundReceivingService.PostReceiptCommand(UUID.randomUUID(), List.of(
                        new WmsInboundReceivingService.LineReceiptCommand(
                                lineId, new BigDecimal(qty), new BigDecimal(qty), BigDecimal.ZERO,
                                null, List.of(), serials))));
    }

    private BigDecimal onHand(Fixture f) {
        return balance(f, "on_hand_qty");
    }

    private BigDecimal reserved(Fixture f) {
        return balance(f, "reserved_qty");
    }

    private BigDecimal available(Fixture f) {
        return balance(f, "available_qty");
    }

    private BigDecimal balance(Fixture f, String column) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(b.%s), 0.0000)
                FROM inventory_balances b
                WHERE b.tenant_id = ? AND b.item_id =
                  (SELECT id FROM items WHERE tenant_id = ? AND public_id = ?)
                """.formatted(column), BigDecimal.class,
                f.tenantId(), f.tenantId(), f.itemPublicId());
    }

    private String shipmentStatus(Fixture f, String publicId) {
        return jdbc.queryForObject("SELECT status FROM outbound_shipments WHERE tenant_id = ? AND public_id = ?",
                String.class, f.tenantId(), publicId);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private void revokePermission(Fixture fixture, String permissionCode) {
        jdbc.update("""
                DELETE rp FROM role_permissions rp
                JOIN permissions p ON p.id = rp.permission_id
                JOIN membership_roles mr ON mr.role_id = rp.role_id
                WHERE mr.tenant_id = ? AND mr.membership_id = ? AND p.permission_code = ?
                """, fixture.tenantId(), fixture.principal().membershipId(), permissionCode);
    }

    private Fixture fixture(String tracking) {
        String tenantPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO tenants (public_id, tenant_code, legal_name, display_name, status, timezone, default_currency)
                VALUES (?, ?, 'Outbound Test Legal', 'Outbound Test', 'ACTIVE', 'Asia/Jakarta', 'IDR')
                """, tenantPublicId, "OB_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        long tenantId = jdbc.queryForObject("SELECT id FROM tenants WHERE public_id = ?", Long.class, tenantPublicId);

        String userPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO users (public_id, email, password_hash, full_name, status)
                VALUES (?, ?, 'test-hash-not-used', 'Outbound Test User', 'ACTIVE')
                """, userPublicId, "outbound-" + UUID.randomUUID() + "@example.test");
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id = ?", Long.class, userPublicId);
        String membershipPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO tenant_memberships (public_id, tenant_id, user_id, status, joined_at)
                VALUES (?, ?, ?, 'ACTIVE', UTC_TIMESTAMP(6))
                """, membershipPublicId, tenantId, userId);
        long membershipId = jdbc.queryForObject("SELECT id FROM tenant_memberships WHERE public_id = ?",
                Long.class, membershipPublicId);

        String rolePublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO roles (public_id, tenant_id, role_code, role_name, description, is_system_role, status)
                VALUES (?, ?, ?, 'Outbound Test Role', 'Integration test role', 0, 'ACTIVE')
                """, rolePublicId, tenantId, "OB_TEST_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        long roleId = jdbc.queryForObject("SELECT id FROM roles WHERE public_id = ?", Long.class, rolePublicId);
        jdbc.update("INSERT INTO membership_roles (tenant_id, membership_id, role_id) VALUES (?, ?, ?)",
                tenantId, membershipId, roleId);
        jdbc.update("""
                INSERT INTO role_permissions (role_id, permission_id)
                SELECT ?, id FROM permissions
                WHERE permission_code IN (
                  'WMS_INVENTORY_RESERVE',
                  'WMS_INBOUND_RECEIPT_READ', 'WMS_INBOUND_RECEIPT_CREATE',
                  'WMS_INBOUND_RECEIPT_UPDATE', 'WMS_INBOUND_RECEIPT_POST',
                  'WMS_OUTBOUND_SHIPMENT_READ', 'WMS_OUTBOUND_SHIPMENT_CREATE',
                  'WMS_OUTBOUND_SHIPMENT_UPDATE', 'WMS_OUTBOUND_SHIPMENT_ALLOCATE',
                  'WMS_OUTBOUND_SHIPMENT_RELEASE',
                  'WMS_PICKING_READ', 'WMS_PICKING_CREATE', 'WMS_PICKING_ASSIGN',
                  'WMS_PICKING_START', 'WMS_PICKING_CONFIRM',
                  'WMS_PACKING_READ', 'WMS_PACKING_CREATE', 'WMS_PACKING_READY',
                  'WMS_PACKING_ASSIGN', 'WMS_PACKING_START', 'WMS_PACKING_PACKAGE',
                  'WMS_PACKING_SEAL', 'WMS_PACKING_COMPLETE',
                  'WMS_SHIPPING_READ', 'WMS_SHIPPING_SHIP',
                  'WMS_TRANSFER_READ', 'WMS_TRANSFER_CREATE', 'WMS_TRANSFER_RELEASE',
                  'WMS_TRANSFER_DISPATCH', 'WMS_TRANSFER_RECEIVE'
                )
                """, roleId);

        String warehousePublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO warehouses (public_id, tenant_id, warehouse_code, warehouse_name, status)
                VALUES (?, ?, ?, 'Outbound Test Warehouse', 'ACTIVE')
                """, warehousePublicId, tenantId, "WH_" + UUID.randomUUID().toString().substring(0, 8));
        long warehouseId = jdbc.queryForObject("SELECT id FROM warehouses WHERE public_id = ?", Long.class, warehousePublicId);

        String receivingLocationPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO warehouse_locations
                  (public_id, tenant_id, warehouse_id, location_code, location_name, location_type,
                   is_receivable, allow_mixed_skus, allow_mixed_lots, status)
                VALUES (?, ?, ?, ?, 'Receiving', 'RECEIVING', 1, 1, 1, 'ACTIVE')
                """, receivingLocationPublicId, tenantId, warehouseId,
                "RCV_" + UUID.randomUUID().toString().substring(0, 8));

        String supplierPublicId = partner(tenantId, "SUPPLIER", "Supplier");
        String customerPublicId = partner(tenantId, "CUSTOMER", "Customer");
        String itemPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO items (public_id, tenant_id, sku, item_name, base_uom_id, tracking_method, status)
                VALUES (?, ?, ?, 'Outbound Test Item', (SELECT id FROM units_of_measure WHERE uom_code = 'EA'), ?, 'ACTIVE')
                """, itemPublicId, tenantId, "OB_" + UUID.randomUUID().toString().substring(0, 12), tracking);
        WmsAuthenticatedPrincipal principal = new WmsAuthenticatedPrincipal(userPublicId, tenantId,
                tenantPublicId, membershipId, membershipPublicId, Set.of());
        return new Fixture(tenantId, warehousePublicId, receivingLocationPublicId,
                supplierPublicId, customerPublicId, itemPublicId, membershipPublicId, principal);
    }

    private String partner(long tenantId, String role, String name) {
        String publicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO business_partners (public_id, tenant_id, partner_code, partner_name, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, publicId, tenantId, role.substring(0, 3) + "_" + UUID.randomUUID().toString().substring(0, 8),
                "Outbound Test " + name);
        long id = jdbc.queryForObject("SELECT id FROM business_partners WHERE public_id = ?", Long.class, publicId);
        jdbc.update("INSERT INTO business_partner_roles (tenant_id, business_partner_id, role_type) VALUES (?, ?, ?)",
                tenantId, id, role);
        return publicId;
    }

    @Test
    void outboundShipmentRejectsForeignTenantWarehouseCustomerAndItemReferencesWithoutSideEffects() {
        Fixture otherTenant = fixture("NONE");
        String ownShipmentId = createShipment(fixture);
        assertNotNull(ownShipmentId);
        int shipmentCountBefore = count("SELECT COUNT(*) FROM outbound_shipments WHERE tenant_id=?", fixture.tenantId());
        int lineCountBefore = count("SELECT COUNT(*) FROM outbound_shipment_lines WHERE tenant_id=?", fixture.tenantId());
        int auditCountBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", fixture.tenantId());

        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> shipmentService.create(fixture.principal(),
                        new WmsOutboundShipmentService.CreateShipmentCommand(
                                otherTenant.warehousePublicId(), fixture.customerPublicId(), null,
                                "CROSS-WH-" + UUID.randomUUID(), null, "SALES", null, null)));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> shipmentService.create(fixture.principal(),
                        new WmsOutboundShipmentService.CreateShipmentCommand(
                                fixture.warehousePublicId(), otherTenant.customerPublicId(), null,
                                "CROSS-CUSTOMER-" + UUID.randomUUID(), null, "SALES", null, null)));
        assertThrows(com.zirocraft.zirologistics.wms.application.WmsResourceNotFoundException.class,
                () -> shipmentService.addLine(fixture.principal(), ownShipmentId,
                        new WmsOutboundShipmentService.ShipmentLineCommand(
                                otherTenant.itemPublicId(), new BigDecimal("1.0000"), null)));

        assertEquals(shipmentCountBefore,
                count("SELECT COUNT(*) FROM outbound_shipments WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(lineCountBefore,
                count("SELECT COUNT(*) FROM outbound_shipment_lines WHERE tenant_id=?", fixture.tenantId()));
        assertEquals(auditCountBefore,
                count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", fixture.tenantId()));
        assertEquals("DRAFT", shipmentStatus(fixture, ownShipmentId));
        assertEquals(new BigDecimal("5.0000"), onHand(fixture));
        assertEquals(BigDecimal.ZERO.setScale(4), reserved(fixture));

        String validLineId = addLine(fixture, ownShipmentId, "1.0000");
        assertNotNull(validLineId);
        assertEquals(1, count("SELECT COUNT(*) FROM outbound_shipment_lines WHERE tenant_id=? AND public_id=?",
                fixture.tenantId(), validLineId));
    }

    @Test
    void outboundAllocationRejectsForeignTenantNestedShipmentLineWithoutReservingStock() {
        Fixture otherTenant = fixture("NONE");
        String ownShipmentId = createShipment(fixture);
        String foreignShipmentId = createShipment(otherTenant);
        String foreignLineId = addLine(otherTenant, foreignShipmentId, "1.0000");

        BigDecimal reservedBefore = reserved(fixture);
        int allocationsBefore = count(
                "SELECT COUNT(*) FROM outbound_shipment_allocations WHERE tenant_id = ?", fixture.tenantId());

        assertThrows(WmsResourceNotFoundException.class, () -> shipmentService.allocate(
                fixture.principal(), ownShipmentId, foreignLineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, BigDecimal.ONE, List.of())))));

        assertEquals(reservedBefore, reserved(fixture));
        assertEquals(allocationsBefore, count(
                "SELECT COUNT(*) FROM outbound_shipment_allocations WHERE tenant_id = ?", fixture.tenantId()));
        assertEquals("DRAFT", shipmentStatus(fixture, ownShipmentId));
    }

    @Test
    void outboundReleaseRejectsForeignTenantPrincipalWithoutChangingShipmentOrReservation() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "1.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, BigDecimal.ONE, List.of()))));
        Fixture otherTenant = fixture("NONE");
        int auditBefore = count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id = ? AND subject_public_id = ?",
                fixture.tenantId(), shipmentId);

        assertThrows(WmsResourceNotFoundException.class,
                () -> shipmentService.release(otherTenant.principal(), shipmentId));

        assertEquals("DRAFT", shipmentStatus(fixture, shipmentId));
        assertEquals(BigDecimal.ONE.setScale(4), reserved(fixture));
        assertEquals(auditBefore, count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id = ? AND subject_public_id = ?",
                fixture.tenantId(), shipmentId));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id = ? AND subject_public_id = ?
                  AND event_type = 'OUTBOUND_SHIPMENT_RELEASED'
                """, fixture.tenantId(), shipmentId));
    }


    @Test
    void outboundAllocationRejectsLineOwnedByAnotherShipmentInSameTenant() {
        String firstShipmentId = createShipment(fixture);
        String secondShipmentId = createShipment(fixture);
        String secondShipmentLineId = addLine(fixture, secondShipmentId, "1.0000");

        BigDecimal reservedBefore = reserved(fixture);
        int allocationsBefore = count(
                "SELECT COUNT(*) FROM outbound_shipment_allocations WHERE tenant_id = ?", fixture.tenantId());
        int auditBefore = count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id = ?", fixture.tenantId());

        assertThrows(WmsResourceNotFoundException.class, () -> shipmentService.allocate(
                fixture.principal(), firstShipmentId, secondShipmentLineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, BigDecimal.ONE, List.of())))));

        assertEquals(reservedBefore, reserved(fixture));
        assertEquals(allocationsBefore, count(
                "SELECT COUNT(*) FROM outbound_shipment_allocations WHERE tenant_id = ?", fixture.tenantId()));
        assertEquals(auditBefore, count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id = ?", fixture.tenantId()));
        assertEquals("DRAFT", shipmentStatus(fixture, firstShipmentId));
        assertEquals("DRAFT", shipmentStatus(fixture, secondShipmentId));
    }

    @Test
    void outboundAllocationRejectsMixedTenantBulkSerialIdsAtomically() {
        Fixture ownSerialTenant = fixture("SERIAL");
        receive(ownSerialTenant, "1.0000", List.of("OWN-" + UUID.randomUUID()));
        Fixture foreignSerialTenant = fixture("SERIAL");
        receive(foreignSerialTenant, "1.0000", List.of("FOREIGN-" + UUID.randomUUID()));

        String ownSerialId = jdbc.queryForObject("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? ORDER BY id DESC LIMIT 1
                """, String.class, ownSerialTenant.tenantId());
        String foreignSerialId = jdbc.queryForObject("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? ORDER BY id DESC LIMIT 1
                """, String.class, foreignSerialTenant.tenantId());

        String shipmentId = createShipment(ownSerialTenant);
        String lineId = addLine(ownSerialTenant, shipmentId, "2.0000");
        int allocationsBefore = count(
                "SELECT COUNT(*) FROM outbound_shipment_allocations WHERE tenant_id = ?",
                ownSerialTenant.tenantId());

        assertThrows(WmsResourceNotFoundException.class, () -> shipmentService.allocate(
                ownSerialTenant.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                ownSerialTenant.receivingLocationPublicId(), null, new BigDecimal("2.0000"),
                                List.of(ownSerialId, foreignSerialId))))));

        assertEquals(BigDecimal.ZERO.setScale(4), reserved(ownSerialTenant));
        assertEquals(allocationsBefore, count(
                "SELECT COUNT(*) FROM outbound_shipment_allocations WHERE tenant_id = ?",
                ownSerialTenant.tenantId()));
        assertEquals("DRAFT", shipmentStatus(ownSerialTenant, shipmentId));
    }

    @Test
    void rejectedPartialReleasePreservesShipmentStateAndReservation() {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("3.0000"), List.of()))));

        assertEquals("DRAFT", shipmentStatus(fixture, shipmentId));
        assertEquals(new BigDecimal("3.0000"), reserved(fixture));
        assertEquals(new BigDecimal("2.0000"), available(fixture));

        assertThrows(IllegalStateException.class, () -> shipmentService.release(fixture.principal(), shipmentId));

        assertEquals("DRAFT", shipmentStatus(fixture, shipmentId));
        assertEquals(new BigDecimal("3.0000"), reserved(fixture));
        assertEquals(new BigDecimal("2.0000"), available(fixture));
        assertEquals(0, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id = ? AND subject_public_id = ?
                  AND event_type = 'OUTBOUND_SHIPMENT_RELEASED'
                """, fixture.tenantId(), shipmentId));
    }

    @Test
    void concurrentReleaseRequestsAllowOnlyOneShipmentStateTransition() throws Exception {
        String shipmentId = createShipment(fixture);
        String lineId = addLine(fixture, shipmentId, "5.0000");
        shipmentService.allocate(fixture.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                fixture.receivingLocationPublicId(), null, new BigDecimal("5.0000"), List.of()))));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> attempt = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent release barrier timed out");
                }
                try {
                    shipmentService.release(fixture.principal(), shipmentId);
                    return true;
                } catch (IllegalStateException rejected) {
                    return false;
                }
            };
            Future<Boolean> first = executor.submit(attempt);
            Future<Boolean> second = executor.submit(attempt);
            assertTrue(ready.await(10, TimeUnit.SECONDS),
                    "Both independent requests must reach the release barrier");
            start.countDown();

            int successfulTransitions = (first.get(30, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(30, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, successfulTransitions);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        assertEquals("RELEASED", shipmentStatus(fixture, shipmentId));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM tenant_audit_events
                WHERE tenant_id = ? AND subject_public_id = ?
                  AND event_type = 'OUTBOUND_SHIPMENT_RELEASED'
                """, fixture.tenantId(), shipmentId));
    }


    @Test
    void pickingRejectsMixedTenantSerialIdsWithoutChangingPickingOrInventoryState() {
        Fixture ownTenant = fixture("SERIAL");
        receive(ownTenant, "2.0000", List.of("PICK-OWN-" + UUID.randomUUID(), "PICK-OWN-" + UUID.randomUUID()));
        Fixture foreignTenant = fixture("SERIAL");
        receive(foreignTenant, "1.0000", List.of("PICK-FOREIGN-" + UUID.randomUUID()));

        List<String> ownSerialIds = jdbc.queryForList("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? ORDER BY id
                """, String.class, ownTenant.tenantId());
        String foreignSerialId = jdbc.queryForObject("""
                SELECT public_id FROM inventory_serials
                WHERE tenant_id = ? ORDER BY id DESC LIMIT 1
                """, String.class, foreignTenant.tenantId());

        String shipmentId = createShipment(ownTenant);
        String lineId = addLine(ownTenant, shipmentId, "2.0000");
        shipmentService.allocate(ownTenant.principal(), shipmentId, lineId,
                new WmsOutboundShipmentService.AllocationCommand(List.of(
                        new WmsOutboundShipmentService.AllocationLine(
                                ownTenant.receivingLocationPublicId(), null, new BigDecimal("2.0000"), ownSerialIds))));
        shipmentService.release(ownTenant.principal(), shipmentId);

        String taskId = (String) pickingService.create(ownTenant.principal(),
                new WmsPickingManagementService.CreatePickingCommand(shipmentId,
                        "PICK-MIXED-" + UUID.randomUUID().toString().substring(0, 8), "NORMAL", null))
                .get("public_id");
        pickingService.assign(ownTenant.principal(), taskId,
                new WmsPickingManagementService.AssignPickingCommand(ownTenant.membershipPublicId()));
        pickingService.start(ownTenant.principal(), taskId);

        String staging = UUID.randomUUID().toString();
        long warehouseId = jdbc.queryForObject(
                "SELECT id FROM warehouses WHERE tenant_id=? AND public_id=?",
                Long.class, ownTenant.tenantId(), ownTenant.warehousePublicId());
        jdbc.update("""
                INSERT INTO warehouse_locations(public_id,tenant_id,warehouse_id,location_code,
                  location_name,location_type,status)
                VALUES(?,?,?,?,'Picking Staging','STAGING','ACTIVE')
                """, staging, ownTenant.tenantId(), warehouseId,
                "STG_" + UUID.randomUUID().toString().substring(0, 8));

        int ledgerBefore = count("SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", ownTenant.tenantId());
        int confirmationsBefore = count(
                "SELECT COUNT(*) FROM picking_confirmations WHERE tenant_id=?", ownTenant.tenantId());
        int auditBefore = count("SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", ownTenant.tenantId());
        int allocatedBefore = count("""
                SELECT COUNT(*) FROM picking_task_line_serials ps
                JOIN picking_task_lines pl
                  ON pl.id = ps.picking_task_line_id AND pl.tenant_id = ps.tenant_id
                WHERE ps.tenant_id=? AND pl.picking_task_id=(
                  SELECT id FROM picking_tasks WHERE tenant_id=? AND public_id=?
                ) AND ps.status='ALLOCATED'
                """, ownTenant.tenantId(), ownTenant.tenantId(), taskId);

        assertThrows(IllegalArgumentException.class, () -> pickingService.confirm(
                ownTenant.principal(), taskId, 1,
                new WmsPickingManagementService.ConfirmPickingCommand(UUID.randomUUID(),
                        new BigDecimal("2.0000"), staging,
                        List.of(ownSerialIds.getFirst(), foreignSerialId), null)));

        assertEquals(ledgerBefore, count(
                "SELECT COUNT(*) FROM inventory_ledger WHERE tenant_id=?", ownTenant.tenantId()));
        assertEquals(confirmationsBefore, count(
                "SELECT COUNT(*) FROM picking_confirmations WHERE tenant_id=?", ownTenant.tenantId()));
        assertEquals(auditBefore, count(
                "SELECT COUNT(*) FROM tenant_audit_events WHERE tenant_id=?", ownTenant.tenantId()));
        assertEquals(allocatedBefore, count("""
                SELECT COUNT(*) FROM picking_task_line_serials ps
                JOIN picking_task_lines pl
                  ON pl.id = ps.picking_task_line_id AND pl.tenant_id = ps.tenant_id
                WHERE ps.tenant_id=? AND pl.picking_task_id=(
                  SELECT id FROM picking_tasks WHERE tenant_id=? AND public_id=?
                ) AND ps.status='ALLOCATED'
                """, ownTenant.tenantId(), ownTenant.tenantId(), taskId));
        assertEquals("IN_PROGRESS", pickingService.get(ownTenant.principal(), taskId).get("status"));
        assertEquals("PICKING", shipmentStatus(ownTenant, shipmentId));
        assertEquals(new BigDecimal("2.0000"), reserved(ownTenant));
        assertEquals(new BigDecimal("2.0000"), onHand(ownTenant));
        assertEquals(1, count("""
                SELECT COUNT(*) FROM inventory_serials WHERE tenant_id = ? AND public_id = ?
                """, foreignTenant.tenantId(), foreignSerialId));
    }

    private WmsAuthenticatedPrincipal independentShippingPrincipal(Fixture fixture) {
        String userPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO users (public_id, email, password_hash, full_name, status)
                VALUES (?, ?, 'test-hash-not-used', 'Independent Shipping User', 'ACTIVE')
                """, userPublicId, "shipping-independent-" + UUID.randomUUID() + "@example.test");
        long userId = jdbc.queryForObject("SELECT id FROM users WHERE public_id = ?",
                Long.class, userPublicId);
        String membershipPublicId = UUID.randomUUID().toString();
        jdbc.update("""
                INSERT INTO tenant_memberships (public_id, tenant_id, user_id, status, joined_at)
                VALUES (?, ?, ?, 'ACTIVE', UTC_TIMESTAMP(6))
                """, membershipPublicId, fixture.tenantId(), userId);
        long membershipId = jdbc.queryForObject("SELECT id FROM tenant_memberships WHERE public_id = ?",
                Long.class, membershipPublicId);
        long creatorMembershipId = jdbc.queryForObject(
                "SELECT id FROM tenant_memberships WHERE tenant_id = ? AND public_id = ?",
                Long.class, fixture.tenantId(), fixture.membershipPublicId());
        long roleId = jdbc.queryForObject("""
                SELECT role_id FROM membership_roles
                WHERE tenant_id = ? AND membership_id = ? ORDER BY role_id LIMIT 1
                """, Long.class, fixture.tenantId(), creatorMembershipId);
        jdbc.update("INSERT INTO membership_roles (tenant_id, membership_id, role_id) VALUES (?, ?, ?)",
                fixture.tenantId(), membershipId, roleId);
        String tenantPublicId = jdbc.queryForObject(
                "SELECT public_id FROM tenants WHERE id = ?", String.class, fixture.tenantId());
        return new WmsAuthenticatedPrincipal(userPublicId, fixture.tenantId(), tenantPublicId,
                membershipId, membershipPublicId, Set.of());
    }

    private record Fixture(long tenantId, String warehousePublicId, String receivingLocationPublicId,
                           String supplierPublicId, String customerPublicId, String itemPublicId,
                           String membershipPublicId, WmsAuthenticatedPrincipal principal) {}
}
