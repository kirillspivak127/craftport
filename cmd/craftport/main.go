package main

import (
	"fmt"
	"log"
	"net/http"

	"github.com/kirillspivak127/craftport/internal/app"
)

func main() {
	store := app.NewStore("servers")

	templates, err := app.LoadTemplates()
	if err != nil {
		log.Fatal(err)
	}

	mux := http.NewServeMux()
	mux.HandleFunc("GET /{$}", func(w http.ResponseWriter, r *http.Request) {
		servers, err := store.List()
		if err != nil {
			log.Printf("list servers: %v", err)
			http.Error(w, "Не удалось загрузить список серверов", http.StatusInternalServerError)
			return
		}

		w.Header().Set("Content-Type", "text/html")

		data := struct {
			Servers []app.Server
		}{
			Servers: servers,
		}

		if err := templates.ExecuteTemplate(w, "layout", data); err != nil {
			log.Printf("render servers: %v", err)
		}
	})
	mux.HandleFunc("GET /healthz", func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprintln(w, "ok")
	})

	log.Fatal(http.ListenAndServe(":8080", mux))
}
