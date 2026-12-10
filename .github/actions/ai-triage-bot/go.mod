module aitriage

go 1.27

// google.golang.org/genai is fetched during the workflow via
// `go get google.golang.org/genai@latest` + `go mod tidy` (see action.yml),
// so the version is intentionally not pinned here — it resolves to
// whatever is current when the Action runs, not when the code was written.

require google.golang.org/genai v1.76.0

require (
	cloud.google.com/go v0.116.0 // indirect
	cloud.google.com/go/auth v0.9.3 // indirect
	cloud.google.com/go/compute/metadata v0.5.0 // indirect
	github.com/golang/groupcache v0.0.0-20210331224755-41bb18bfe9da // indirect
	github.com/google/go-cmp v0.6.0 // indirect
	github.com/google/s2a-go v0.1.8 // indirect
	github.com/googleapis/enterprise-certificate-proxy v0.3.4 // indirect
	github.com/gorilla/websocket v1.5.4-0.20240701034025-d67f41855da4 // indirect
	go.opencensus.io v0.24.0 // indirect
	golang.org/x/crypto v0.62.0 // indirect
	golang.org/x/net v0.62.0 // indirect
	golang.org/x/sys v0.44.0 // indirect
	golang.org/x/text v0.41.0 // indirect
	google.golang.org/genproto/googleapis/rpc v0.0.0-20240903143218-8af14fe29dc1 // indirect
	google.golang.org/grpc v1.84.0 // indirect
	google.golang.org/protobuf v1.36.5 // indirect
)
