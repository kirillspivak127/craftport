package main

import (
	"errors"
	"fmt"
	"html"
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

	runtime := app.NewDockerRuntime("servers")

	mux.HandleFunc("POST /servers/{id}/deploy", func(w http.ResponseWriter, r *http.Request) {
		id := r.PathValue("id")

		server, err := store.Load(id)
		if err != nil {
			log.Printf("load server %q for deploy: %v", id, err)
			failAction(w, r, err)
			return
		}

		if err := runtime.Deploy(r.Context(), server); err != nil {
			log.Printf("deploy server %q: %v", id, err)
			failAction(w, r, err)
			return
		}

		log.Printf("deployed server %q", id)
		finishAction(w, r)
	})

	mux.HandleFunc("POST /servers/{id}/stop", func(w http.ResponseWriter, r *http.Request) {
		id := r.PathValue("id")

		if _, err := store.Load(id); err != nil {
			log.Printf("load server %q for stop: %v", id, err)
			failAction(w, r, err)
			return
		}

		if err := runtime.Stop(r.Context(), id); err != nil {
			log.Printf("stop server %q: %v", id, err)
			failAction(w, r, err)
			return
		}

		log.Printf("stopped server %q", id)
		finishAction(w, r)
	})

	log.Fatal(http.ListenAndServe(":8080", mux))
}

func isHTMX(r *http.Request) bool {
	return r.Header.Get("HX-Request") == "true"
}

func actionMessage(err error) string {
	switch {
	case errors.Is(err, app.ErrBusy):
		return "Операция уже выполняется"
	case errors.Is(err, app.ErrNotFound):
		return "Сервер не найден"
	case errors.Is(err, app.ErrInvalid):
		return "Некорректная конфигурация сервера"
	default:
		return "Не удалось выполнить операцию"
	}
}

func actionStatus(err error) int {
	switch {
	case errors.Is(err, app.ErrBusy):
		return http.StatusConflict
	case errors.Is(err, app.ErrNotFound):
		return http.StatusNotFound
	case errors.Is(err, app.ErrInvalid):
		return http.StatusBadRequest
	default:
		return http.StatusInternalServerError
	}
}

func failAction(w http.ResponseWriter, r *http.Request, err error) {
	msg := actionMessage(err)

	if isHTMX(r) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		fmt.Fprintf(w, `<div class="alert alert-danger">%s</div>`, html.EscapeString(msg))
		return
	}

	http.Error(w, msg, actionStatus(err))
}

func finishAction(w http.ResponseWriter, r *http.Request) {
	if isHTMX(r) {
		w.Header().Set("HX-Redirect", "/")
		w.WriteHeader(http.StatusOK)
		return
	}

	http.Redirect(w, r, "/", http.StatusSeeOther)
}
