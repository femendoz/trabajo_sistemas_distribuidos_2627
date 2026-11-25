# Mini-servidor DNS

Servidor con direcciones en XML, lista de direcciones bloqueadas, caché y reenvío a DNS externo en caso de necesitarlo. Incluye consola de administración por TCP, DNS sobre TCP (en caso de que la petición del cliente sea en ese protocolo) y comprobación de salid de IPs.

# Pruebas realizadas

- Recepción de la petición UDP

```console
dig @127.0.0.1 -p 5300 example.com +noedns +tries=1 +time=1
```

En Windows: **COMPROBAR**

```console
nslookup -port=5300 example.com 127.0.0.1
``` 