package cl.multitienda;

import cl.multitienda.inventario.*;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.Principal;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

class InventarioTest {
    private InventarioController api;
    private final Principal operador = () -> "operador";
    private final Principal lector = () -> "lector";

    @BeforeEach void preparar() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        var db = new JdbcTemplate(ds);
        db.execute("create table inventario_estado(id integer primary key, contenido text, modificado boolean default false)");
        db.update("insert into inventario_estado(id) values(1)");
        db.execute("create table cuentas(nombre varchar primary key, rol varchar, permisos varchar, activa boolean)");
        db.update("insert into cuentas values('operador','OPERADOR','movimiento',true),('lector','GERENCIA','reportes',true)");
        db.execute("create table inventario_recibos(actor varchar,llave varchar,firma text,resultado text,primary key(actor,llave))");
        var json = new ObjectMapper().findAndRegisterModules().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        api = new InventarioController(db, json, new TransactionTemplate(new DataSourceTransactionManager(ds)));
    }

    private MovimientoRequest entrada(String llave) {
        return new MovimientoRequest("SUC-01","CAF-001","ENTRADA",2,"Ingreso de prueba","",0,llave);
    }

    @Test void saldoCompartidoYReintento() {
        var uno = api.movimiento(operador, entrada("una"));
        var dos = api.movimiento(operador, entrada("una"));
        assertEquals(uno.getValor(), dos.getValor());
        assertEquals(50, dos.getValor().getNuevoSaldo());
        assertEquals(1, api.leer(lector).getMovimientos().size());
        assertEquals("STOCK_CAMBIO", assertThrows(FalloDatos.class,
            () -> api.movimiento(operador, entrada("otra"))).getCodigo());
        assertEquals(1, api.leer(lector).getMovimientos().size());
    }

    @Test void permisosEnServidor() {
        assertEquals("ROL", assertThrows(FalloDatos.class,
            () -> api.movimiento(lector, entrada("sin-permiso"))).getCodigo());
        assertTrue(api.leer(operador).getExistencias().stream().allMatch(e -> e.getTiendaId().equals("SUC-01")));
    }
}
