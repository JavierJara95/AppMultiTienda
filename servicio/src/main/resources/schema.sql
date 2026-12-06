CREATE TABLE IF NOT EXISTS cuentas (
 nombre VARCHAR(40) PRIMARY KEY, hash VARCHAR(100) NOT NULL,
 rol VARCHAR(20) NOT NULL, permisos VARCHAR(250) NOT NULL
);
ALTER TABLE cuentas ADD COLUMN IF NOT EXISTS activa BOOLEAN DEFAULT TRUE NOT NULL;

CREATE TABLE IF NOT EXISTS inventario_estado (
    id INTEGER PRIMARY KEY CHECK (id = 1), contenido TEXT, modificado BOOLEAN NOT NULL DEFAULT FALSE
);
INSERT INTO inventario_estado(id) VALUES (1) ON CONFLICT DO NOTHING;
CREATE TABLE IF NOT EXISTS inventario_recibos (
    actor VARCHAR(40) NOT NULL, llave VARCHAR(100) NOT NULL, firma TEXT NOT NULL,
    resultado TEXT NOT NULL, PRIMARY KEY (actor,llave)
);
CREATE TABLE IF NOT EXISTS inventario_preferencias (
    actor VARCHAR(40) REFERENCES cuentas(nombre) ON DELETE CASCADE, clave VARCHAR(250),
    valor TEXT NOT NULL, PRIMARY KEY(actor,clave)
);

CREATE TABLE IF NOT EXISTS sesiones (
    huella CHAR(64) PRIMARY KEY,
    nombre VARCHAR(40) NOT NULL REFERENCES cuentas(nombre) ON DELETE CASCADE,
    vence TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS sesiones_vencimiento ON sesiones(vence);

-- Perfil editable sin cambiar la identidad usada por permisos o inventario.
ALTER TABLE cuentas ADD COLUMN IF NOT EXISTS nombre_visible VARCHAR(80) NOT NULL DEFAULT '';
ALTER TABLE cuentas ADD COLUMN IF NOT EXISTS correo VARCHAR(120) NOT NULL DEFAULT '';
CREATE TABLE IF NOT EXISTS recuperaciones (
    nombre VARCHAR(40) PRIMARY KEY REFERENCES cuentas(nombre) ON DELETE CASCADE,
    huella CHAR(64) NOT NULL,
    vence TIMESTAMP WITH TIME ZONE NOT NULL
);
