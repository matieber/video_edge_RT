package main

import (
	"fmt"
	"io"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// Mutex para evitar que un reintento pise el archivo mientras una conexión previa aún se está cerrando.
var uploadMu sync.Mutex

// Directorio donde se guardan los archivos recibidos.
const outputDir = "./uploads"

// Nombres fijos de destino por tipo de archivo.
const (
	destVideo = "ultimo_video_recibido.mp4"
	destROI   = "ultimo_sesion_roi.bin"
)

func main() {
	// Crear directorio de uploads si no existe.
	if err := os.MkdirAll(outputDir, 0755); err != nil {
		log.Fatalf("Error creando directorio de uploads: %v", err)
	}

	http.HandleFunc("/upload", handleUpload)

	addr := "0.0.0.0:8080"
	fmt.Printf("Servidor de pruebas energéticas escuchando en %s\n", addr)
	fmt.Println("Endpoint: POST /upload")
	fmt.Println("  - Enviar .mp4 → se guarda como", destVideo)
	fmt.Println("  - Enviar .bin → se guarda como", destROI)
	fmt.Println()

	log.Fatal(http.ListenAndServe(addr, nil))
}

// handleUpload recibe un body binario por POST y lo guarda en disco,
// sobrescribiendo siempre el mismo archivo destino según el tipo detectado.
func handleUpload(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Solo se acepta POST", http.StatusMethodNotAllowed)
		return
	}

	// Determinar el tipo de archivo recibido.
	destFile := detectDestination(r)

	destPath := filepath.Join(outputDir, destFile)

	uploadMu.Lock()
	defer uploadMu.Unlock()

	// Crear/truncar el archivo destino y copiar el body.
	f, err := os.Create(destPath)
	if err != nil {
		log.Printf("ERROR: No se pudo crear archivo %s: %v", destPath, err)
		http.Error(w, "Error interno al guardar archivo", http.StatusInternalServerError)
		return
	}
	defer f.Close()

	written, err := io.Copy(f, r.Body)
	if err != nil {
		log.Printf("ERROR: Fallo al escribir archivo %s: %v", destPath, err)
		http.Error(w, "Error interno al escribir archivo", http.StatusInternalServerError)
		return
	}

	// Línea de auditoría en consola.
	timestamp := time.Now().Format("2006-01-02 15:04:05.000")
	fmt.Printf("[%s] Iteración recibida | Archivo sobrescrito: %s | Tamaño: %d bytes\n",
		timestamp, destFile, written)

	w.Header().Set("Connection", "close")
	w.WriteHeader(http.StatusOK)
	fmt.Fprintf(w, "OK - %s (%d bytes)\n", destFile, written)
}

// detectDestination determina el nombre del archivo destino basándose en:
// 1. Header personalizado "X-Filename" enviado por el cliente.
// 2. Query param "filename" (ej: /upload?filename=sesion_roi.bin).
// 3. Content-Type del request.
// Si no se puede determinar, se usa el destino de video por defecto.
func detectDestination(r *http.Request) string {
	// Opción 1: Header personalizado X-Filename.
	if filename := r.Header.Get("X-Filename"); filename != "" {
		if isBinFile(filename) {
			return destROI
		}
		return destVideo
	}

	// Opción 2: Query parameter "filename".
	if filename := r.URL.Query().Get("filename"); filename != "" {
		if isBinFile(filename) {
			return destROI
		}
		return destVideo
	}

	// Opción 3: Content-Type.
	contentType := r.Header.Get("Content-Type")
	if strings.Contains(contentType, "octet-stream") || strings.Contains(contentType, "bin") {
		return destROI
	}

	// Default: asumir video.
	return destVideo
}

// isBinFile determina si el nombre de archivo corresponde a un .bin.
func isBinFile(filename string) bool {
	lower := strings.ToLower(filename)
	return strings.HasSuffix(lower, ".bin") || strings.Contains(lower, "roi")
}
