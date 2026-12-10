-- Esquema consolidado, reconstruido a partir de estadisticas_empresariales.db-wal.
-- Las sentencias se separan con la linea "--//" porque los triggers contienen ';'.
CREATE TABLE IF NOT EXISTS empresa (
    id_empresa       INTEGER PRIMARY KEY,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    identificacion   TEXT,
    moneda           TEXT NOT NULL DEFAULT 'ARS' CHECK (length(moneda) = 3),
    zona_horaria     TEXT NOT NULL DEFAULT 'America/Argentina/Buenos_Aires',
    creada_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    activa           INTEGER NOT NULL DEFAULT 1 CHECK (activa IN (0,1))
)
--//
CREATE TABLE IF NOT EXISTS usuario (
    id_usuario       INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    email            TEXT NOT NULL COLLATE NOCASE,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    hash_contrasena  TEXT NOT NULL,
    rol              TEXT NOT NULL CHECK (rol IN ('ADMINISTRADOR','ANALISTA','LECTOR')),
    activo           INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0,1)),
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    FOREIGN KEY (id_empresa) REFERENCES empresa(id_empresa) ON DELETE RESTRICT,
    UNIQUE (id_empresa, email),
    UNIQUE (id_usuario, id_empresa)
)
--//
CREATE TABLE IF NOT EXISTS conjunto_datos (
    id_conjunto      INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    descripcion      TEXT,
    creado_por       INTEGER,
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    actualizado_en   TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    archivado        INTEGER NOT NULL DEFAULT 0 CHECK (archivado IN (0,1)),
    FOREIGN KEY (id_empresa) REFERENCES empresa(id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (creado_por, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT,
    UNIQUE (id_conjunto, id_empresa),
    UNIQUE (id_empresa, nombre)
)
--//
CREATE TABLE IF NOT EXISTS campo_datos (
    id_campo         INTEGER PRIMARY KEY,
    id_conjunto      INTEGER NOT NULL,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    clave            TEXT NOT NULL CHECK (length(trim(clave)) > 0),
    tipo_dato        TEXT NOT NULL CHECK (tipo_dato IN ('TEXTO','ENTERO','DECIMAL','FECHA','BOOLEANO')),
    obligatorio      INTEGER NOT NULL DEFAULT 0 CHECK (obligatorio IN (0,1)),
    permite_unico    INTEGER NOT NULL DEFAULT 0 CHECK (permite_unico IN (0,1)),
    posicion         INTEGER NOT NULL CHECK (posicion >= 1),
    activo           INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0,1)),
    FOREIGN KEY (id_conjunto) REFERENCES conjunto_datos(id_conjunto) ON DELETE RESTRICT,
    UNIQUE (id_conjunto, clave),
    UNIQUE (id_conjunto, posicion),
    UNIQUE (id_campo, id_conjunto)
)
--//
CREATE TABLE IF NOT EXISTS registro_datos (
    id_registro      INTEGER PRIMARY KEY,
    id_conjunto      INTEGER NOT NULL,
    id_empresa       INTEGER NOT NULL,
    creado_por       INTEGER,
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    actualizado_en   TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    archivado        INTEGER NOT NULL DEFAULT 0 CHECK (archivado IN (0,1)),
    FOREIGN KEY (id_conjunto, id_empresa) REFERENCES conjunto_datos(id_conjunto, id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (creado_por, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT,
    UNIQUE (id_registro, id_conjunto)
)
--//
-- NOTA: la definicion completa de valor_campo quedo truncada en el WAL; se reconstruye
-- a partir de los triggers (valor_texto, valor_numero, valor_entero, valor_fecha, valor_booleano).
CREATE TABLE IF NOT EXISTS valor_campo (
    id_registro      INTEGER NOT NULL,
    id_campo         INTEGER NOT NULL,
    id_conjunto      INTEGER NOT NULL,
    valor_texto      TEXT,
    valor_numero     REAL,
    valor_entero     INTEGER,
    valor_fecha      TEXT,
    valor_booleano   INTEGER CHECK (valor_booleano IN (0,1)),
    PRIMARY KEY (id_registro, id_campo),
    FOREIGN KEY (id_registro, id_conjunto) REFERENCES registro_datos(id_registro, id_conjunto) ON DELETE CASCADE,
    FOREIGN KEY (id_campo, id_conjunto) REFERENCES campo_datos(id_campo, id_conjunto) ON DELETE RESTRICT
)
--//
CREATE TABLE IF NOT EXISTS importacion (
    id_importacion   INTEGER PRIMARY KEY,
    id_conjunto      INTEGER NOT NULL,
    id_empresa       INTEGER NOT NULL,
    id_usuario       INTEGER NOT NULL,
    nombre_archivo   TEXT NOT NULL,
    formato          TEXT NOT NULL CHECK (formato IN ('CSV','XLSX')),
    estado           TEXT NOT NULL CHECK (estado IN ('PREVIA','CONFIRMADA','CANCELADA','ERROR')),
    filas_leidas     INTEGER NOT NULL DEFAULT 0 CHECK (filas_leidas >= 0),
    filas_importadas INTEGER NOT NULL DEFAULT 0 CHECK (filas_importadas >= 0),
    filas_rechazadas INTEGER NOT NULL DEFAULT 0 CHECK (filas_rechazadas >= 0),
    detalle_errores  TEXT,
    iniciada_en      TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    finalizada_en    TEXT,
    FOREIGN KEY (id_conjunto, id_empresa) REFERENCES conjunto_datos(id_conjunto, id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_usuario, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT
)
--//
CREATE TABLE IF NOT EXISTS indicador (
    id_indicador     INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    id_conjunto      INTEGER NOT NULL,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    tipo_calculo     TEXT NOT NULL CHECK (tipo_calculo IN
        ('CANTIDAD','SUMA','PROMEDIO','MEDIANA','MINIMO','MAXIMO','VARIACION_ABSOLUTA','VARIACION_PORCENTUAL')),
    id_campo         INTEGER,
    descripcion      TEXT,
    configuracion_json TEXT,
    creado_por       INTEGER,
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    FOREIGN KEY (id_conjunto, id_empresa) REFERENCES conjunto_datos(id_conjunto, id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_campo, id_conjunto) REFERENCES campo_datos(id_campo, id_conjunto) ON DELETE RESTRICT,
    FOREIGN KEY (creado_por, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT,
    UNIQUE (id_empresa, nombre)
)
--//
CREATE TABLE IF NOT EXISTS analisis_guardado (
    id_analisis      INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    id_usuario       INTEGER NOT NULL,
    id_conjunto      INTEGER NOT NULL,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    filtros_json     TEXT NOT NULL DEFAULT '{}',
    parametros_json  TEXT NOT NULL DEFAULT '{}',
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    actualizado_en   TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    FOREIGN KEY (id_empresa) REFERENCES empresa(id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_usuario, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_conjunto, id_empresa) REFERENCES conjunto_datos(id_conjunto, id_empresa) ON DELETE RESTRICT
)
--//
CREATE TABLE IF NOT EXISTS dashboard (
    id_dashboard     INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    id_usuario       INTEGER NOT NULL,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    configuracion_json TEXT NOT NULL DEFAULT '{}',
    compartido       INTEGER NOT NULL DEFAULT 0 CHECK (compartido IN (0,1)),
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    actualizado_en   TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    FOREIGN KEY (id_usuario, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_empresa) REFERENCES empresa(id_empresa) ON DELETE RESTRICT,
    UNIQUE (id_empresa, nombre)
)
--//
CREATE TABLE IF NOT EXISTS informe (
    id_informe       INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    id_usuario       INTEGER NOT NULL,
    nombre           TEXT NOT NULL CHECK (length(trim(nombre)) > 0),
    formato          TEXT NOT NULL CHECK (formato IN ('CSV','XLSX','PDF')),
    parametros_json  TEXT NOT NULL DEFAULT '{}',
    ruta_archivo     TEXT,
    estado           TEXT NOT NULL CHECK (estado IN ('GENERANDO','COMPLETADO','ERROR')),
    creado_en        TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    FOREIGN KEY (id_usuario, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_empresa) REFERENCES empresa(id_empresa) ON DELETE RESTRICT
)
--//
CREATE TABLE IF NOT EXISTS auditoria (
    id_auditoria     INTEGER PRIMARY KEY,
    id_empresa       INTEGER NOT NULL,
    id_usuario       INTEGER,
    accion           TEXT NOT NULL,
    entidad          TEXT NOT NULL,
    id_entidad       TEXT,
    detalle_json     TEXT,
    ocurrido_en      TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    FOREIGN KEY (id_empresa) REFERENCES empresa(id_empresa) ON DELETE RESTRICT,
    FOREIGN KEY (id_usuario, id_empresa) REFERENCES usuario(id_usuario, id_empresa) ON DELETE RESTRICT
)
--//
CREATE INDEX IF NOT EXISTS idx_usuario_empresa ON usuario(id_empresa)
--//
CREATE INDEX IF NOT EXISTS idx_conjunto_empresa ON conjunto_datos(id_empresa)
--//
CREATE INDEX IF NOT EXISTS idx_registro_conjunto ON registro_datos(id_conjunto)
--//
CREATE INDEX IF NOT EXISTS idx_registro_empresa ON registro_datos(id_empresa)
--//
CREATE INDEX IF NOT EXISTS idx_valor_campo_conjunto ON valor_campo(id_campo, id_conjunto)
--//
CREATE INDEX IF NOT EXISTS idx_importacion_conjunto ON importacion(id_conjunto)
--//
CREATE INDEX IF NOT EXISTS idx_auditoria_empresa ON auditoria(id_empresa, ocurrido_en)
--//
CREATE TRIGGER IF NOT EXISTS proteger_tipo_campo_con_datos
BEFORE UPDATE OF tipo_dato ON campo_datos
FOR EACH ROW
WHEN NEW.tipo_dato <> OLD.tipo_dato
 AND EXISTS (SELECT 1 FROM valor_campo v WHERE v.id_campo = OLD.id_campo AND v.id_conjunto = OLD.id_conjunto)
BEGIN
    SELECT RAISE(ABORT, 'No se puede cambiar el tipo de un campo que ya tiene valores');
END
--//
CREATE TRIGGER IF NOT EXISTS validar_valor_campo_insert
BEFORE INSERT ON valor_campo
FOR EACH ROW
BEGIN
    SELECT CASE
        WHEN NOT EXISTS (
            SELECT 1 FROM campo_datos c
            WHERE c.id_campo = NEW.id_campo AND c.id_conjunto = NEW.id_conjunto
              AND (
                (c.tipo_dato = 'TEXTO' AND NEW.valor_texto IS NOT NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'ENTERO' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NOT NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'DECIMAL' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NOT NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'FECHA' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NOT NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'BOOLEANO' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NOT NULL)
              )
        )
        THEN RAISE(ABORT, 'El valor no coincide con el tipo de campo')
    END;
END
--//
CREATE TRIGGER IF NOT EXISTS validar_valor_campo_update
BEFORE UPDATE ON valor_campo
FOR EACH ROW
BEGIN
    SELECT CASE
        WHEN NOT EXISTS (
            SELECT 1 FROM campo_datos c
            WHERE c.id_campo = NEW.id_campo
              AND c.id_conjunto = NEW.id_conjunto
              AND (
                (c.tipo_dato = 'TEXTO' AND NEW.valor_texto IS NOT NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'ENTERO' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NOT NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'DECIMAL' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NOT NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'FECHA' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NOT NULL AND NEW.valor_booleano IS NULL)
             OR (c.tipo_dato = 'BOOLEANO' AND NEW.valor_texto IS NULL AND NEW.valor_numero IS NULL AND NEW.valor_entero IS NULL AND NEW.valor_fecha IS NULL AND NEW.valor_booleano IS NOT NULL)
              )
        )
        THEN RAISE(ABORT, 'El valor no coincide con el tipo de campo')
    END;
END
--//
CREATE TRIGGER IF NOT EXISTS validar_valor_unico_insert
BEFORE INSERT ON valor_campo
FOR EACH ROW
WHEN EXISTS (
    SELECT 1 FROM campo_datos c
    JOIN valor_campo v ON v.id_campo = c.id_campo AND v.id_conjunto = c.id_conjunto
    WHERE c.id_campo = NEW.id_campo AND c.id_conjunto = NEW.id_conjunto AND c.permite_unico = 1
      AND ((NEW.valor_texto IS NOT NULL AND v.valor_texto = NEW.valor_texto)
        OR (NEW.valor_numero IS NOT NULL AND v.valor_numero = NEW.valor_numero)
        OR (NEW.valor_entero IS NOT NULL AND v.valor_entero = NEW.valor_entero)
        OR (NEW.valor_fecha IS NOT NULL AND v.valor_fecha = NEW.valor_fecha)
        OR (NEW.valor_booleano IS NOT NULL AND v.valor_booleano = NEW.valor_booleano))
)
BEGIN
    SELECT RAISE(ABORT, 'El valor debe ser unico para este campo');
END
--//
CREATE TRIGGER IF NOT EXISTS validar_valor_unico_update
BEFORE UPDATE ON valor_campo
FOR EACH ROW
WHEN EXISTS (
    SELECT 1 FROM campo_datos c
    JOIN valor_campo v ON v.id_campo = c.id_campo AND v.id_conjunto = c.id_conjunto
    WHERE c.id_campo = NEW.id_campo AND c.id_conjunto = NEW.id_conjunto AND c.permite_unico = 1
      AND v.id_registro <> OLD.id_registro
      AND ((NEW.valor_texto IS NOT NULL AND v.valor_texto = NEW.valor_texto)
        OR (NEW.valor_numero IS NOT NULL AND v.valor_numero = NEW.valor_numero)
        OR (NEW.valor_entero IS NOT NULL AND v.valor_entero = NEW.valor_entero)
        OR (NEW.valor_fecha IS NOT NULL AND v.valor_fecha = NEW.valor_fecha)
        OR (NEW.valor_booleano IS NOT NULL AND v.valor_booleano = NEW.valor_booleano))
)
BEGIN
    SELECT RAISE(ABORT, 'El valor debe ser unico para este campo');
END
