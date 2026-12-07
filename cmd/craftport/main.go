package main

import (
	"fmt"
	"log"
	"net/http"

	"github.com/kirillspivak127/craftport/internal/app"
)

func main() {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /{$}", func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprintln(w, "craftport")
	})
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprintln(w, "ok")
	})

	store := app.NewStore("servers")

	mux.HandleFunc("GET /debug/servers", func(w http.ResponseWriter, r *http.Request) {
		servers, err := store.List()
		if err != nil {
			http.Error(w, err.Error(), http.StatusInternalServerError)
			return
		}

		for _, server := range servers {
			fmt.Fprintf(w, "%s\t%s\n", server.ID, server.Name)
		}
	})

	log.Fatal(http.ListenAndServe(":8080", mux))
}
