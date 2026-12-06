using Microsoft.OpenApi.Models;
using Swashbuckle.AspNetCore.SwaggerGen;

namespace ReportesApi;

/// <summary>
/// Los endpoints POST/PUT leen el multipart a mano (HttpRequest), por lo que Swagger no ve sus campos.
/// Este filtro describe el cuerpo para poder probar el CRUD desde Swagger UI.
/// </summary>
public class FormularioReporteFilter : IOperationFilter
{
    public void Apply(OpenApiOperation op, OperationFilterContext ctx)
    {
        var metodo = ctx.ApiDescription.HttpMethod;
        var ruta = ctx.ApiDescription.RelativePath ?? "";
        if (!ruta.StartsWith("api/reportes") || ruta.Contains("fotos")) return;
        if (metodo is not ("POST" or "PUT")) return;

        OpenApiSchema Texto(string desc, string? ejemplo = null, string[]? valores = null)
        {
            var s = new OpenApiSchema { Type = "string", Description = desc };
            if (ejemplo is not null) s.Example = new Microsoft.OpenApi.Any.OpenApiString(ejemplo);
            if (valores is not null) s.Enum = valores.Select(v => (Microsoft.OpenApi.Any.IOpenApiAny)new Microsoft.OpenApi.Any.OpenApiString(v)).ToList();
            return s;
        }
        OpenApiSchema Foto(string desc) => new() { Type = "string", Format = "binary", Description = desc };

        var obligatorios = new HashSet<string> { "reportante", "documento", "telefono", "tipo", "lugar", "descripcion", "fechaAccidente" };
        if (metodo == "POST") { obligatorios.Add("foto1"); obligatorios.Add("foto2"); }

        var schema = new OpenApiSchema
        {
            Type = "object",
            Required = obligatorios,
            Properties =
            {
                ["reportante"] = Texto("Nombre del reportante", "Ana Pérez"),
                ["documento"] = Texto("Documento de identidad", "1234567890"),
                ["telefono"] = Texto("Teléfono", "3001234567"),
                ["tipo"] = Texto("Tipo de accidente", "choque", new[] { "choque", "atropello", "volcamiento", "otro" }),
                ["lugar"] = Texto("Lugar", "Calle 10 con Carrera 5"),
                ["descripcion"] = Texto("Descripción", "Choque leve entre dos vehículos"),
                ["heridos"] = new OpenApiSchema { Type = "boolean", Description = "¿Hay heridos?" },
                ["fechaAccidente"] = Texto("Fecha ISO 8601", "2026-12-05T10:30:00"),
                ["foto1"] = Foto(metodo == "POST" ? "Foto 1 (OBLIGATORIA, JPEG/PNG)" : "Foto 1 (reemplaza la anterior)"),
                ["foto2"] = Foto(metodo == "POST" ? "Foto 2 (OBLIGATORIA, JPEG/PNG)" : "Foto 2 (reemplaza la anterior)"),
                ["foto3"] = Foto("Foto 3 (opcional)"),
                ["foto4"] = Foto("Foto 4 (opcional)"),
            }
        };
        op.RequestBody = new OpenApiRequestBody
        {
            Required = true,
            Content = { ["multipart/form-data"] = new OpenApiMediaType { Schema = schema } }
        };
    }
}
