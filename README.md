# Nexora
Sistema de análisis estadístico

Nexora es una aplicación de escritorio desarrollada en Java, orientada a pequeñas y medianas empresas (PYMEs), que permite importar, organizar y analizar datos empresariales para facilitar la generación de información útil para la toma de decisiones.

**Funcionalidades**
_Gestión multiempresa_: aislamiento de información entre empresas.
_Control de acceso_: usuarios, roles y permisos.
_Importación de datos_: archivos CSV, Excel y PDF con vista previa y validación.
_Análisis estadístico_: cálculo de indicadores y estadísticas descriptivas.
_Dashboard_: visualización de resultados y análisis guardados.
_Exportación de informes_: formatos CSV, Excel y PDF.
_Auditoría_: registro de operaciones relevantes.
_Copias de seguridad_: respaldo y restauración de la base de datos.

**Tecnologías utilizadas**
Java 17
JavaFX 21
Maven
SQLite
JDBC
Gson
Apache POI
Apache PDFBox
JUnit 5
TestFX

**Arquitectura**
El proyecto está organizado en capas para separar responsabilidades y facilitar el mantenimiento:
_Modelo_: entidades y estructura de datos.
_Repositorio_: acceso y persistencia de datos.
_Servicio_: lógica de negocio.
_Vista_: interfaz gráfica.
_Base de datos_: persistencia local mediante SQLite.

**Estructura del proyecto**
Nexora/
|--src/
|  |--main/
|  |  |--java/
|  |  L--resources/
|  L--test/
|--pom.xml
L--.gitignore

**Requisitos**
Java 17 o superior.
Maven para compilar y ejecutar el proyecto desde el código fuente.

**Estado del proyecto**
Versión inicial: 1.0.0
Proyecto en etapa de preparación para su distribución y validación comercial.

**Auditoría**
Desarrollado como proyecto de software independiente, con foco en soluciones de análisis de información para pequeñas y medianas empresas.
