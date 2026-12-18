# SmartFinance — Back-end

API para organização de finanças pessoais. O SmartFinance reúne contas, receitas, despesas, categorias, parcelas e pagamentos para ajudar o usuário a acompanhar suas movimentações e os efeitos delas no saldo.

Este repositório contém o back-end em Java e Spring Boot. A interface está no repositório [SmartFinance Front-end](https://github.com/joaoalbuquerque-dev/smartfinance-front-angular).

## Funcionalidades

- Cadastro de usuário e gerenciamento do próprio perfil e senha.
- Autenticação e autorização com Spring Security e OAuth2.
- Contas, receitas e despesas vinculadas ao usuário.
- Categorias compartilhadas, administradas por usuários com papel de administrador.
- Movimentações parceladas, registro de pagamentos e reversão de pagamentos.
- Validação dos dados e tratamento de erros nas operações da API.

## Arquitetura

```mermaid
flowchart LR
    Browser["Navegador<br/>Angular + TypeScript"]
    API["Spring Boot<br/>API REST + autenticação"]
    DB[("Banco de dados")]

    Browser -->|"OAuth2 / PKCE e HTTP + JSON"| API
    API -->|"JPA / Hibernate"| DB
```

No back-end, os controllers recebem requisições, os serviços aplicam regras de negócio e os repositories acessam os dados. DTOs definem os dados recebidos e devolvidos pela API.

O front-end usa OAuth2 Authorization Code com PKCE como cliente público, sem expor um `client_secret` no navegador. A API também possui um cliente confidencial com grant personalizado de senha; suas credenciais não devem ser usadas no front-end. Requisições autenticadas enviam `Authorization: Bearer <token>`.

## Tecnologias e decisões

- Java 21, Spring Boot 4, Spring Web, Spring Security e Spring Authorization Server.
- Spring Data JPA e Hibernate para persistência; H2 para o perfil de testes.
- Maven para dependências, build e testes.
- `BigDecimal` e colunas decimais para valores monetários, evitando problemas de precisão de ponto flutuante em cálculos financeiros.

O driver PostgreSQL está declarado no projeto, mas a configuração incluída é a do H2 em memória. Para usar um banco persistente, é necessário configurar uma fonte de dados apropriada.

## Como executar

### Pré-requisitos

- JDK 21 ou compatível, Maven e Git.
- Para executar a interface, Node.js e npm em versões compatíveis com o Angular instalado no [front-end](https://github.com/joaoalbuquerque-dev/smartfinance-front-angular).

### Iniciar a API

O cliente confidencial usado pelo fluxo legado de senha exige credenciais próprias. Elas não possuem valor padrão no projeto: forneça-as pelo ambiente (ou, em produção, pelo seu gerenciador de segredos) antes de iniciar a API. Nunca versione essas variáveis ou um arquivo `.env`.

No PowerShell, por exemplo:

```powershell
$env:CLIENT_ID = "um-identificador-do-cliente"
$env:CLIENT_SECRET = "um-segredo-aleatorio-gerado-para-este-ambiente"
```

Em produção, configure `CLIENT_ID` e `CLIENT_SECRET` no provedor de execução. Se alguma delas estiver ausente ou vazia, a aplicação falha ao iniciar; o valor do segredo não é registrado em log.

```bash
git clone https://github.com/joaoalbuquerque-dev/smartfinance-springboot4-jpa.git
cd smartfinance-springboot4-jpa
mvn spring-boot:run
```

A API inicia em `http://localhost:8080`. A configuração atual ativa o perfil `test`, que cria um banco H2 em memória e carrega `data-test.sql`. Os dados desse banco são temporários e se perdem ao encerrar a aplicação. O console H2 fica em `http://localhost:8080/h2-console`; a URL JDBC é `jdbc:h2:mem:testdb`, o usuário é `sa` e a senha está em branco.

Em outro terminal, siga as instruções do [front-end](https://github.com/joaoalbuquerque-dev/smartfinance-front-angular) e acesse `http://localhost:4200`. A configuração atual de CORS e o endereço de retorno do login incluem essa origem. Esses endereços são de desenvolvimento e devem ser revistos para publicação.

### Executar os testes

```bash
mvn test
```

Os testes incluem regras de serviços e fluxos de integração, como autenticação e operações da API. Os testes de integração usam um servidor e banco de dados de teste.

## API

Por padrão, os recursos financeiros exigem autenticação. As permissões são verificadas no back-end; consulte os controllers para as regras completas de cada operação.

| Recurso | Operações principais | Acesso |
| --- | --- | --- |
| `/users` | `POST` cadastra usuário; `GET`, `GET /{id}`, `PUT /{id}` e `DELETE /{id}` gerenciam usuários | Cadastro público; gerenciamento por administrador |
| `/users/me` | `GET` consulta e `PUT` atualiza o perfil autenticado | Usuário ou administrador |
| `/users/me/password` | `PUT` altera a senha após verificar a senha atual | Usuário ou administrador |
| `/accounts` e `/accounts/{id}` | `GET`, `POST`, `PUT` e `DELETE` | Usuário |
| `/categories` e `/categories/{id}` | `GET`, `POST`, `PUT` e `DELETE` | Consulta por usuário ou administrador; escrita por administrador |
| `/movements` e `/movements/{id}` | `GET`, `POST`, `PUT` e `DELETE` | Listagem por usuário ou administrador; demais operações por usuário |
| `/payments` e `/payments/{id}` | `GET`, `POST` e `DELETE` | Usuário |

Consultas de contas, movimentações e pagamentos trabalham com recursos vinculados ao usuário autenticado. Na atualização de uma conta, envie `bank` e `accountType`; o saldo é alterado pelas operações financeiras.

### Exemplo de movimentação

`POST /movements`, com token válido e IDs de conta e categoria existentes:

```json
{
  "description": "Compra no mercado",
  "amount": 75.50,
  "transactionDate": "2026-12-17T15:30:00Z",
  "transactionType": "EXPENSE",
  "accountId": 1,
  "categoryId": 1,
  "installments": []
}
```

A resposta inclui, entre outros campos, o identificador da movimentação, `categoryId`, `categoryName` e a lista `installments`.

## Regras de negócio

- Cada movimentação possui uma categoria; uma categoria pode estar em várias movimentações.
- Categorias compartilhadas são gerenciadas por administradores e não podem ser excluídas enquanto estiverem vinculadas a movimentações.
- Movimentações sem parcelas alteram o saldo da conta; nas parceladas, o saldo é atualizado quando as parcelas são pagas.
- A API impede pagamento duplicado da mesma parcela. Excluir um pagamento reverte seu efeito no saldo e retorna a parcela ao estado pendente.
- Uma movimentação com parcelas pagas não pode ser editada ou excluída até que os pagamentos sejam removidos. A conta de uma movimentação existente não pode ser alterada.
- Valores aceitam até duas casas decimais. Os centavos restantes de uma divisão são distribuídos nas últimas parcelas, com diferença máxima de um centavo; cada parcela deve ter pelo menos R$ 0,01.

## Banco existente e migração de categorias

A mudança de várias categorias para uma categoria por movimentação não migra dados automaticamente. Antes de executar esta versão com um banco persistente, faça backup e defina como mapear categorias pessoais para compartilhadas e qual categoria preservar em cada movimentação que tinha mais de uma. Migre os vínculos para `tb_movement.category_id` e valide o histórico antes de remover a tabela antiga. Não recrie o banco se for necessário preservar os dados existentes.

## Status

Projeto em desenvolvimento e aprendizado. A configuração incluída é voltada à execução local; antes de publicar, revise banco, autenticação, credenciais, URLs e demais configurações do ambiente.

## Autor

[João Albuquerque](https://github.com/joaoalbuquerque-dev)
