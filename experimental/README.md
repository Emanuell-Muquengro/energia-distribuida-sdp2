# Experimental — Node Launcher

Serviço **opcional** que permite arrancar e parar Consumer Nodes **a partir da interface Angular**.
Não faz parte do build principal (não está no `pom.xml` da raiz).

```bash
# a partir da RAIZ do projecto
mvn -f experimental/launcher/pom.xml clean package
java -jar experimental/launcher/target/launcher-1.0.0.jar     # http://127.0.0.1:8070
```
No dashboard Angular aparece o painel **"Gestão de nós (experimental)"** só quando o Launcher está a correr.

API: `GET /api/launched` · `POST /api/launched {id, name, port, seedExample}` · `DELETE /api/launched/{id}`

Segurança: só escuta em 127.0.0.1; comando sem shell (lista de argumentos); id validado; portas reservadas; máx. 10 nós.
