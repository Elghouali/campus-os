package ma.enset.reservations.inventory;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={
 "spring.datasource.url=${TEST_INVENTORY_JDBC_URL:jdbc:h2:mem:allocation_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
 "spring.datasource.username=${TEST_INVENTORY_DB_USER:sa}",
 "spring.datasource.password=${TEST_INVENTORY_DB_PASSWORD:}",
 "inventory.api-password=inventory-test-only"
})
class AllocationIntegrationTest {
 @Autowired AllocationService allocations;
 @Autowired CatalogueService catalogue;
 @Autowired JdbcTemplate db;
 private String room, equipment;
 private final Instant start=Instant.parse("2030-05-15T10:00:00Z"), end=start.plusSeconds(3600);
 @BeforeEach void seed(){
   room="test-r-"+UUID.randomUUID().toString().substring(0,8);
   equipment="test-e-"+UUID.randomUUID().toString().substring(0,8);
   db.update("insert into inventory_resource(code,name,kind,stock,active) values (?,?,?,?,?)",room,"Test room","ROOM",1,true);
   db.update("insert into inventory_resource(code,name,kind,stock,active) values (?,?,?,?,?)",equipment,"Test equipment","EQUIPMENT",2,true);
 }
 @AfterEach void clean(){
   db.update("delete from inventory_occupancy where resource_code in (?,?)",room,equipment);
   db.update("delete from inventory_resource where code in (?,?)",room,equipment);
 }
 private AllocationController.Command command(String key,Map<String,Integer> items){
   return new AllocationController.Command(UUID.randomUUID().toString(),key,"ALLOCATE",start,end,items);
 }
 @Test void atomicConflictAndReplay(){
   var first=command(UUID.randomUUID().toString(),Map.of(room,1));
   assertEquals("SUCCESS",allocations.execute(first));
   assertEquals("SUCCESS",allocations.execute(first));
   var second=command(UUID.randomUUID().toString(),Map.of(room,1,equipment,1));
   assertEquals("CONFLICT",allocations.execute(second));
   assertEquals(0,db.queryForObject("select count(*) from inventory_occupancy where resource_code=?",Integer.class,equipment));
   assertEquals(1,db.queryForObject("select count(*) from inventory_occupancy where resource_code=?",Integer.class,room));
   var cancel=new AllocationController.Command(UUID.randomUUID().toString(),first.requestKey(),"CANCEL",start,end,Map.of());
   assertEquals("SUCCESS",allocations.execute(cancel));
   assertEquals("SUCCESS",allocations.execute(cancel));
   assertEquals("CONFLICT",allocations.execute(second));
   assertEquals("SUCCESS",allocations.execute(command(second.requestKey(),Map.of(room,1,equipment,1))));
 }
 @Test void catalogueCannotInvalidateConfirmedOccupancy(){
   var first=command(UUID.randomUUID().toString(),Map.of(room,1,equipment,2));
   assertEquals("SUCCESS",allocations.execute(first));
   var deactivate=new CatalogueController.ResourceInput(room,"Test room","ROOM",1,false);
   var reduce=new CatalogueController.ResourceInput(equipment,"Test equipment","EQUIPMENT",1,true);
   assertEquals(org.springframework.http.HttpStatus.CONFLICT,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->catalogue.save(deactivate)).getStatusCode());
   assertEquals(org.springframework.http.HttpStatus.CONFLICT,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->catalogue.save(reduce)).getStatusCode());
   assertEquals(org.springframework.http.HttpStatus.CONFLICT,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->catalogue.add(new CatalogueController.BlockInput(room,start,end,1))).getStatusCode());
   long id=db.queryForObject("select id from inventory_occupancy where resource_code=?",Long.class,room);
   assertEquals(org.springframework.http.HttpStatus.NOT_FOUND,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->catalogue.remove(id)).getStatusCode());
   assertEquals(1,db.queryForObject("select count(*) from inventory_occupancy where resource_code=?",Integer.class,room));
 }
 @Test void externalBlocksPreventAllocationAndReleaseWhenRemoved(){
   catalogue.add(new CatalogueController.BlockInput(room,start,end,1));
   var attempt=command(UUID.randomUUID().toString(),Map.of(room,1));
   assertEquals("CONFLICT",allocations.execute(attempt));
   long id=db.queryForObject("select id from inventory_occupancy where resource_code=?",Long.class,room);
   catalogue.remove(id);
   assertEquals("SUCCESS",allocations.execute(command(attempt.requestKey(),Map.of(room,1))));
 }
 @Test void reusedOperationIdWithChangedPayloadIsRejected(){
   var first=command(UUID.randomUUID().toString(),Map.of(room,1));
   assertEquals("SUCCESS",allocations.execute(first));
   var tampered=new AllocationController.Command(first.operationId(),first.requestKey(),"ALLOCATE",start,end,Map.of(equipment,1));
   assertEquals(org.springframework.http.HttpStatus.CONFLICT,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->allocations.execute(tampered)).getStatusCode());
   assertEquals(0,db.queryForObject("select count(*) from inventory_occupancy where resource_code=?",Integer.class,equipment));
 }
 @Test void concurrentExclusiveRequestsHaveExactlyOneWinner() throws Exception {
   var a=command(UUID.randomUUID().toString(),Map.of(room,1));
   var b=command(UUID.randomUUID().toString(),Map.of(room,1));
   var gate=new CountDownLatch(1);
   try(var pool=Executors.newFixedThreadPool(2)){
     var one=pool.submit(()->{gate.await();return allocations.execute(a);});
     var two=pool.submit(()->{gate.await();return allocations.execute(b);});
     gate.countDown();
     var results=java.util.List.of(one.get(20,TimeUnit.SECONDS),two.get(20,TimeUnit.SECONDS));
     assertEquals(1,results.stream().filter("SUCCESS"::equals).count());
     assertEquals(1,results.stream().filter("CONFLICT"::equals).count());
   }
 }
}
