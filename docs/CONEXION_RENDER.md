# Corrección de conexión — 6 de diciembre de 2026

- Se restaura Render como destino predeterminado (`https://appmultitienda.onrender.com/`).
- Se retiró la integración con el segundo servicio; Gerencia usa siempre el inventario del backend principal en Render.
- Docker local es opcional, no necesario para ejecutar Android. Se conserva el Dockerfile original de Render.
- Los cambios de perfil, recuperación y Swagger requieren desplegar el backend principal actualizado. No se ha cambiado GitHub ni Render ni la base existente. La migración aditiva debe probarse y respaldarse antes de desplegar.
- La compilación, los tests, la cobertura y la integración siguen pendientes de comprobación. No se puede declarar el 100% de la rúbrica; ya no se incluye ningún segundo servicio.

