# [7.0.0-alpha.2](https://github.com/gravitee-io/gravitee-connector-http/compare/7.0.0-alpha.1...7.0.0-alpha.2) (2026-12-18)


### Bug Fixes

* **websocket:** tie the upstream WebSocket to the client upgrade ([85d2d9d](https://github.com/gravitee-io/gravitee-connector-http/commit/85d2d9d6dc95c9cbb9cd2278c29245683b23efa3))

# [7.0.0-alpha.1](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.9...7.0.0-alpha.1) (2026-12-11)


### Features

* **deps:** upgrade to gravitee-bom and gravitee-node 10.0.0 ([ff8f494](https://github.com/gravitee-io/gravitee-connector-http/commit/ff8f49417af3207732b741881aacf25dbbe0169e))
* **java:** upgrade gravitee-parent to 25.1.2 ([657efd3](https://github.com/gravitee-io/gravitee-connector-http/commit/657efd398263f00ee2841f4f92eb31fce0527b67))


### BREAKING CHANGES

* **java:** requires Java 25.

https://gravitee.atlassian.net/browse/APIM-15551
* **deps:** requires Vert.x 5.2 (gravitee-bom 10, gravitee-node 10, Spring 7.1).
APIM 4.12 to 4.14 (Vert.x 5.0) must stay on the 6.0.x line.

https://gravitee.atlassian.net/browse/APIM-15551

## [6.0.9](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.8...6.0.9) (2026-12-11)


### Bug Fixes

* do not log the reset caused by a cancel as an unexpected error ([3666f42](https://github.com/gravitee-io/gravitee-connector-http/commit/3666f42204bc9edb5de68aa2be6fb59c7a81b1a4))

## [6.0.8](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.7...6.0.8) (2026-12-09)


### Bug Fixes

* keep the query string out of the backend URI in log lines ([8c89f6c](https://github.com/gravitee-io/gravitee-connector-http/commit/8c89f6c7fe70fe6fd05abfd77c40996587a10efa))

## [6.0.7](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.6...6.0.7) (2026-11-27)


### Bug Fixes

* end the upstream span when canceled before the request is sent ([684a275](https://github.com/gravitee-io/gravitee-connector-http/commit/684a27526dacb7bc8a35c9cdc022e64f8a9c12e7))

## [6.0.6](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.5...6.0.6) (2026-11-25)


### Bug Fixes

* use an extended trust manager and skip hostname verification with trustAll ([c98aa09](https://github.com/gravitee-io/gravitee-connector-http/commit/c98aa091ffefc42db1251c213faaff85d400654b))

## [6.0.5](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.4...6.0.5) (2026-10-22)


### Bug Fixes

* release closed http and websocket clients by creating them as uniquely named shared clients ([1988b18](https://github.com/gravitee-io/gravitee-connector-http/commit/1988b18d1dbb47988de39369354b0a9eca1dc2cc))

## [6.0.4](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.3...6.0.4) (2026-10-12)


### Bug Fixes

* release the pool slot when canceled before the upstream request exists ([9c14bc5](https://github.com/gravitee-io/gravitee-connector-http/commit/9c14bc520e94724b6022503386243bab77adedca))

## [6.0.3](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.2...6.0.3) (2026-10-05)


### Bug Fixes

* prevent upstream response body loss on non-keep-alive and chunked endpoints ([53f2fff](https://github.com/gravitee-io/gravitee-connector-http/commit/53f2fff90a320646ed12f456af5be71c4ca638c4))

## [6.0.2](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.1...6.0.2) (2026-09-28)


### Bug Fixes

* do not send Transfer-Encoding header to HTTP/2 upstreams ([d827a09](https://github.com/gravitee-io/gravitee-connector-http/commit/d827a09e26df8d4ae32d937af4de166c85bc5a53))
* mark HTTP/2 upstream requests chunked when streaming a body ([b2de141](https://github.com/gravitee-io/gravitee-connector-http/commit/b2de14168922bf28c9d8a3fea8d9b02f5b37b9ff))

## [6.0.1](https://github.com/gravitee-io/gravitee-connector-http/compare/6.0.0...6.0.1) (2026-09-28)


### Bug Fixes

* **websocket:** negotiate permessage-deflate on the upstream hop ([86bd3e2](https://github.com/gravitee-io/gravitee-connector-http/commit/86bd3e223f75af8b120f6a0eae8dcc1b0d6ed5c9))

# [6.0.0](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.9...6.0.0) (2026-06-23)


### Bug Fixes

* bump gravitee-parent and gravitee orb ([ab3df66](https://github.com/gravitee-io/gravitee-connector-http/commit/ab3df6669d035eb7f0368e4201aa01b5d44c2193))
* close WebSocketClient instances on stop and cache client factories ([b53b4be](https://github.com/gravitee-io/gravitee-connector-http/commit/b53b4beb52cfbe114c10092b10a8dfa4eb77c7c0))
* use a released version of APIM ([2a6cc0b](https://github.com/gravitee-io/gravitee-connector-http/commit/2a6cc0b0253c0565cb05b88727d10921a72c8988))


### Features

* upgrade to vertx 5 ([c4ad6fc](https://github.com/gravitee-io/gravitee-connector-http/commit/c4ad6fc74de6acdf9a61c152a69aa387b35641d9))


### BREAKING CHANGES

* upgrade to vertx 5.x

## [5.0.9](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.8...5.0.9) (2026-03-17)


### Bug Fixes

* use set instead of add when copying OTEL-injected headers ([e7c142c](https://github.com/gravitee-io/gravitee-connector-http/commit/e7c142c41bea8d53cd50d29b7703129fa3ebcc07))

## [5.0.8](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.7...5.0.8) (2025-12-18)


### Bug Fixes

* **v2:** handle server null message with actual endpoint ([431c006](https://github.com/gravitee-io/gravitee-connector-http/commit/431c006eb6c446fc9b86bdf85b7b30770ac771d6))

## [5.0.7](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.6...5.0.7) (2025-11-07)


### Bug Fixes

* traceparent header not send to backend when tracing activated for V2 APIs ([830248b](https://github.com/gravitee-io/gravitee-connector-http/commit/830248b7d22a7d4617be9cd054f7ef54d4634bc0))

## [5.0.6](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.5...5.0.6) (2025-10-07)


### Bug Fixes

* add configurable response.maxHeaderSize to handle large server headers ([3e1802c](https://github.com/gravitee-io/gravitee-connector-http/commit/3e1802cd12cd59615148a287d29b697a033bd1ae))

## [5.0.5](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.4...5.0.5) (2025-05-23)


### Bug Fixes

* check if response endHandler is not null before invoking it ([4f2d060](https://github.com/gravitee-io/gravitee-connector-http/commit/4f2d0607bd5aa2ae1fc634a2c923fa0fb9c24cc2))

## [5.0.4](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.3...5.0.4) (2025-04-14)


### Bug Fixes

* changed reference 'event' to 'exEvent' ([44a7541](https://github.com/gravitee-io/gravitee-connector-http/commit/44a75413a9778e47a2b0a733291d3164f0c0f190))

## [5.0.3](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.2...5.0.3) (2025-02-14)


### Bug Fixes

* remove graceful shutdown on stop http connector ([4e564bb](https://github.com/gravitee-io/gravitee-connector-http/commit/4e564bb68f92cb3328a3d176bd553f9c4e054035))

## [5.0.2](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.1...5.0.2) (2025-01-22)


### Bug Fixes

* null check for drainHandler ([7323ae9](https://github.com/gravitee-io/gravitee-connector-http/commit/7323ae9d0035f08d3ad2f06af60348400bad5f69))

## [5.0.1](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.0...5.0.1) (2025-01-14)


### Bug Fixes

* set SSL for https requests only ([e182058](https://github.com/gravitee-io/gravitee-connector-http/commit/e182058765db9af81e04cca9ece61b53e86c1d6b))

# [5.0.0](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.4...5.0.0) (2024-12-30)


### Bug Fixes

* avoid some NPE when connection has failed ([b652a34](https://github.com/gravitee-io/gravitee-connector-http/commit/b652a34fed9f710a7262ff85f212793de79dff2c))
* **deps:** use apim latest alpha ([4e4b16f](https://github.com/gravitee-io/gravitee-connector-http/commit/4e4b16f1d59495643dfda3ff0b75667d8ac2721b))
* revert "reapply ByteBuf optimization" ([633abc5](https://github.com/gravitee-io/gravitee-connector-http/commit/633abc55eb039de9ea0082a3a6a6861b6e6570ed))


### Features

* support new OpenTelemetry feature ([54672dd](https://github.com/gravitee-io/gravitee-connector-http/commit/54672ddff7a6fdcd20ee0138f45feafe5da54a44))


### BREAKING CHANGES

* Tracing plugin has been removed and is now embedded inside node framework

# [5.0.0-alpha.3](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.0-alpha.2...5.0.0-alpha.3) (2024-12-30)


### Bug Fixes

* **deps:** use apim latest alpha ([4e4b16f](https://github.com/gravitee-io/gravitee-connector-http/commit/4e4b16f1d59495643dfda3ff0b75667d8ac2721b))

# [5.0.0-alpha.2](https://github.com/gravitee-io/gravitee-connector-http/compare/5.0.0-alpha.1...5.0.0-alpha.2) (2024-12-20)


### Bug Fixes

* avoid some NPE when connection has failed ([b652a34](https://github.com/gravitee-io/gravitee-connector-http/commit/b652a34fed9f710a7262ff85f212793de79dff2c))

# [5.0.0-alpha.1](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.4-alpha.1...5.0.0-alpha.1) (2024-11-06)


### Features

* support new OpenTelemetry feature ([54672dd](https://github.com/gravitee-io/gravitee-connector-http/commit/54672ddff7a6fdcd20ee0138f45feafe5da54a44))


### BREAKING CHANGES

* Tracing plugin has been removed and is now embedded inside node framework

## [4.0.4-alpha.1](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.3...4.0.4-alpha.1) (2024-10-23)


### Bug Fixes

* revert "reapply ByteBuf optimization" ([633abc5](https://github.com/gravitee-io/gravitee-connector-http/commit/633abc55eb039de9ea0082a3a6a6861b6e6570ed))

## [4.0.4](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.3...4.0.4) (2024-12-12)


### Bug Fixes

* avoid some NPE when connection has failed ([05a286c](https://github.com/gravitee-io/gravitee-connector-http/commit/05a286c3eba6f1fd66375464914b65bfd3118169))

## [4.0.3](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.2...4.0.3) (2024-06-03)


### Bug Fixes

* handle empty chunk on http connection upgrade ([42f6a7c](https://github.com/gravitee-io/gravitee-connector-http/commit/42f6a7c6cbb222895f2139cae287d19f4a235c2f))

## [4.0.2](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.1...4.0.2) (2024-06-03)


### Bug Fixes

* pause the endpoint request when upgrading ([a3bcd99](https://github.com/gravitee-io/gravitee-connector-http/commit/a3bcd99a806bf83f7bf5fd6f1a8b0c9b4c7a7d52))

## [4.0.1](https://github.com/gravitee-io/gravitee-connector-http/compare/4.0.0...4.0.1) (2024-05-21)


### Bug Fixes

* ensure httpClientRequest is not null when there is request content ([5a4a586](https://github.com/gravitee-io/gravitee-connector-http/commit/5a4a586aafbb744acfdd25530b2374f51bc66863))

# [4.0.0](https://github.com/gravitee-io/gravitee-connector-http/compare/3.1.1...4.0.0) (2024-04-02)


### Code Refactoring

* use gravitee-node VertxProxyOptionsUtils ([edb4365](https://github.com/gravitee-io/gravitee-connector-http/commit/edb4365d8867301fcbbf3c694dc5f9235ca5034e))


### BREAKING CHANGES

* requires JDK 17 and gravitee-common 4.0.0. Compatible with APIM 4.4.0 and upper.

## [3.1.1](https://github.com/gravitee-io/gravitee-connector-http/compare/3.1.0...3.1.1) (2024-03-28)


### Bug Fixes

* make keepaliveTimeout not required ([769d87d](https://github.com/gravitee-io/gravitee-connector-http/commit/769d87d22eac55a4f3377e054bd1c9bf339b94f5))

# [3.1.0](https://github.com/gravitee-io/gravitee-connector-http/compare/3.0.3...3.1.0) (2024-03-27)


### Features

* allow to configure keep-alive timeout ([847a27a](https://github.com/gravitee-io/gravitee-connector-http/commit/847a27ae4d0a2ab1f6b96e2e022e1d9dc19f0bc6))

## [3.0.3](https://github.com/gravitee-io/gravitee-connector-http/compare/3.0.2...3.0.3) (2024-01-30)


### Bug Fixes

* detects websocket connection with multi-value connection header ([bb4c392](https://github.com/gravitee-io/gravitee-connector-http/commit/bb4c392d2a9c3ed8af48778580f5ddde9087a327))

## [3.0.2](https://github.com/gravitee-io/gravitee-connector-http/compare/3.0.1...3.0.2) (2024-01-17)


### Bug Fixes

* prevent adding duplicated headers to the backend request ([0785edf](https://github.com/gravitee-io/gravitee-connector-http/commit/0785edfbfac0bdb185f8061bf7e21559bfa31eb5))
* remove host headers in GrpcConnection ([09c4c9c](https://github.com/gravitee-io/gravitee-connector-http/commit/09c4c9c3b0c6eda29442f2aa78eb136153867088))

## [3.0.1](https://github.com/gravitee-io/gravitee-connector-http/compare/3.0.0...3.0.1) (2023-03-22)


### Bug Fixes

* use dedicated EL context when creating connector ([db4d923](https://github.com/gravitee-io/gravitee-connector-http/commit/db4d92354b039dfdb74f5b474dc4909325fd76e8))

# [3.0.0](https://github.com/gravitee-io/gravitee-connector-http/compare/2.1.2...3.0.0) (2023-03-22)


### Bug Fixes

* bump dependencies ([29f709e](https://github.com/gravitee-io/gravitee-connector-http/commit/29f709e5019d063e1d6a83b21ee27cf5feeda357))


### Features

* reapply ByteBuf optimization ([44f1a3d](https://github.com/gravitee-io/gravitee-connector-http/commit/44f1a3d1ae9213c6f3745b7174c695cc24e36999))


### BREAKING CHANGES

* Need Vert.x `4.3.5` or higher

Need Vert.x `4.3.5` or higher due to this issue https://github.com/eclipse-vertx/vert.x/issues/4509

## [2.1.3](https://github.com/gravitee-io/gravitee-connector-http/compare/2.1.2...2.1.3) (2023-03-22)


### Bug Fixes

* use dedicated EL context when creating connector ([db4d923](https://github.com/gravitee-io/gravitee-connector-http/commit/db4d92354b039dfdb74f5b474dc4909325fd76e8))

## [2.1.2](https://github.com/gravitee-io/gravitee-connector-http/compare/2.1.1...2.1.2) (2023-03-21)


### Bug Fixes

* avoid chunk corruption with tls and http1.1 ([a5da167](https://github.com/gravitee-io/gravitee-connector-http/commit/a5da167a1ddf1743a0b1a0cd1d81e44b4642dbed))

## [2.1.1](https://github.com/gravitee-io/gravitee-connector-http/compare/2.1.0...2.1.1) (2023-02-17)


### Bug Fixes

* update validation spec in API proxy config schema form ([81a4fbf](https://github.com/gravitee-io/gravitee-connector-http/commit/81a4fbf836a728029fe641277e63eda7b615822e)), closes [gravitee-io/issues#8698](https://github.com/gravitee-io/issues/issues/8698)

# [2.1.0](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.10...2.1.0) (2023-01-23)


### Features

* websocket frame compression support ([d90695d](https://github.com/gravitee-io/gravitee-connector-http/commit/d90695d22dca92996063618677ab892de7d65085)), closes [gravitee-io/issues#8689](https://github.com/gravitee-io/issues/issues/8689)

## [2.0.10](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.9...2.0.10) (2022-12-22)


### Bug Fixes

* log properly connection error from vertx ([7603160](https://github.com/gravitee-io/gravitee-connector-http/commit/7603160b631734d5f25f7f15543233fb483227aa))

## [2.0.9](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.8...2.0.9) (2022-11-03)


### Bug Fixes

* do not use RxJava stuff for now as it will create a breaking change ([f6992d3](https://github.com/gravitee-io/gravitee-connector-http/commit/f6992d3affa58deaf885e56d9efd20c0a0061d3f))

## [2.0.8](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.7...2.0.8) (2022-11-02)


### Bug Fixes

* allow to optionally propagate accept-encoding ([6d67e6c](https://github.com/gravitee-io/gravitee-connector-http/commit/6d67e6c7ec7e04c60bfb4916d2ab462f6442047f)), closes [gravitee-io/issues#7935](https://github.com/gravitee-io/issues/issues/7935)

## [1.1.12](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.11...1.1.12) (2022-10-26)


### Bug Fixes

* allow to optionally propagate accept-encoding ([6d67e6c](https://github.com/gravitee-io/gravitee-connector-http/commit/6d67e6c7ec7e04c60bfb4916d2ab462f6442047f)), closes [gravitee-io/issues#7935](https://github.com/gravitee-io/issues/issues/7935)

## [2.0.7](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.6...2.0.7) (2022-10-12)


### Bug Fixes

* use native buffer to avoid byte array copy ([1a2ed32](https://github.com/gravitee-io/gravitee-connector-http/commit/1a2ed328cc1aa0d7b36f39366b3f58268f3b3095))

## [2.0.6](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.5...2.0.6) (2022-09-20)


### Bug Fixes

* make ws proxy response connected ([c66ed45](https://github.com/gravitee-io/gravitee-connector-http/commit/c66ed4562f4c8bbab2c4ffb2cd972c71ffd5be4a)), closes [gravitee-io/issues#8253](https://github.com/gravitee-io/issues/issues/8253)

## [2.0.5](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.4...2.0.5) (2022-08-17)


### Bug Fixes

* do not consider `ws` as a secure protocol ([299207b](https://github.com/gravitee-io/gravitee-connector-http/commit/299207b6438869b4767e2c90373587f411fe7dab))
* set WS subprotocols based on `sec-websocket-protocol` header ([88fa7eb](https://github.com/gravitee-io/gravitee-connector-http/commit/88fa7eb12325b7142340811366cc44e1dfb45df8))

## [1.1.11](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.10...1.1.11) (2022-08-17)


### Bug Fixes

* do not consider `ws` as a secure protocol ([299207b](https://github.com/gravitee-io/gravitee-connector-http/commit/299207b6438869b4767e2c90373587f411fe7dab))
* set WS subprotocols based on `sec-websocket-protocol` header ([88fa7eb](https://github.com/gravitee-io/gravitee-connector-http/commit/88fa7eb12325b7142340811366cc44e1dfb45df8))

## [2.0.4](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.3...2.0.4) (2022-07-27)


### Bug Fixes

* return null instead of empty list when getting an undefined header ([22fb429](https://github.com/gravitee-io/gravitee-connector-http/commit/22fb429bda25f9740eec0eb962703c5db0c494cb))

## [2.0.3](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.2...2.0.3) (2022-07-04)


### Bug Fixes

* keep ssl options in grpc endoint ([e2c8356](https://github.com/gravitee-io/gravitee-connector-http/commit/e2c8356985f1ca4c8b5680e6a7f3ba4b956a3df9)), closes [gravitee-io/issues#7760](https://github.com/gravitee-io/issues/issues/7760)
* make the follow redirects ui message more generic ([175eef5](https://github.com/gravitee-io/gravitee-connector-http/commit/175eef5375995ecfbea2c1c1c58d528ad6ab177c))
* propagate multi value header properly ([be778be](https://github.com/gravitee-io/gravitee-connector-http/commit/be778bee8df2b3f7eeb1d7e8bf71e17a23d8ad0e))
* restore HTTP headers backward compatibility ([dd6b28f](https://github.com/gravitee-io/gravitee-connector-http/commit/dd6b28f2d7f62329ee054602ecc75cf31c210a9b)), closes [gravitee-io/issues#7930](https://github.com/gravitee-io/issues/issues/7930)

## [2.0.2](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.1...2.0.2) (2022-06-30)


### Bug Fixes

* make the follow redirects ui message more generic ([4c34e2a](https://github.com/gravitee-io/gravitee-connector-http/commit/4c34e2a805f797606e5b070cf413b0c8518d62a0))

## [2.0.1](https://github.com/gravitee-io/gravitee-connector-http/compare/2.0.0...2.0.1) (2022-06-14)


### Bug Fixes

* forward http headers during connection to websocket upstream ([3ccf06c](https://github.com/gravitee-io/gravitee-connector-http/commit/3ccf06c652ce897fec38bb20a901df533fd490bd)), closes [gravitee-io/issues#7750](https://github.com/gravitee-io/issues/issues/7750)

## [1.1.10](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.9...1.1.10) (2022-07-27)


### Bug Fixes

* return null instead of empty list when getting an undefined header ([22fb429](https://github.com/gravitee-io/gravitee-connector-http/commit/22fb429bda25f9740eec0eb962703c5db0c494cb))

## [1.1.9](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.8...1.1.9) (2022-07-01)


### Bug Fixes

* restore HTTP headers backward compatibility ([dd6b28f](https://github.com/gravitee-io/gravitee-connector-http/commit/dd6b28f2d7f62329ee054602ecc75cf31c210a9b)), closes [gravitee-io/issues#7930](https://github.com/gravitee-io/issues/issues/7930)

## [1.1.8](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.7...1.1.8) (2022-06-30)


### Bug Fixes

* keep ssl options in grpc endoint ([e2c8356](https://github.com/gravitee-io/gravitee-connector-http/commit/e2c8356985f1ca4c8b5680e6a7f3ba4b956a3df9)), closes [gravitee-io/issues#7760](https://github.com/gravitee-io/issues/issues/7760)

## [1.1.7](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.6...1.1.7) (2022-06-30)


### Bug Fixes

* make the follow redirects ui message more generic ([175eef5](https://github.com/gravitee-io/gravitee-connector-http/commit/175eef5375995ecfbea2c1c1c58d528ad6ab177c))

## [1.1.6](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.5...1.1.6) (2022-06-24)


### Bug Fixes

* propagate multi value header properly ([be778be](https://github.com/gravitee-io/gravitee-connector-http/commit/be778bee8df2b3f7eeb1d7e8bf71e17a23d8ad0e))

## [1.1.5](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.4...1.1.5) (2022-06-14)


### Bug Fixes

* forward http headers during connection to websocket upstream ([3ccf06c](https://github.com/gravitee-io/gravitee-connector-http/commit/3ccf06c652ce897fec38bb20a901df533fd490bd)), closes [gravitee-io/issues#7750](https://github.com/gravitee-io/issues/issues/7750)

# [2.0.0](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.4...2.0.0) (2022-05-24)


### Code Refactoring

* use common system proxy options factory ([dc1daae](https://github.com/gravitee-io/gravitee-connector-http/commit/dc1daae625bf6240f80227c149e5ab45ed56cf88))


### BREAKING CHANGES

* this version requires APIM in version 3.18 and upper

## [1.1.4](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.3...1.1.4) (2022-04-26)


### Bug Fixes

* handle sse client side connection close ([fb3c3d9](https://github.com/gravitee-io/gravitee-connector-http/commit/fb3c3d991e3eda943e8bbf8672d8d31dfa02d9f0))

## [1.1.3](https://github.com/gravitee-io/gravitee-connector-http/compare/1.1.2...1.1.3) (2022-04-01)


### Bug Fixes

* support binary stores content ([eba9baf](https://github.com/gravitee-io/gravitee-connector-http/commit/eba9baf3e7c8a6a1f4042f29c98ad0752549e241)), closes [gravitee-io/issues#7405](https://github.com/gravitee-io/issues/issues/7405)
