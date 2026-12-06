using ReportesApi;

var builder = WebApplication.CreateBuilder(args);

// Modo nube si existen GCP_PROJECT y BUCKET; si no, modo local (memoria + disco).
var proyecto = Environment.GetEnvironmentVariable("GCP_PROJECT");
var bucket = Environment.GetEnvironmentVariable("BUCKET");
var apiKey = Environment.GetEnvironmentVariable("API_KEY");   // opcional pero recomendado

if (!string.IsNullOrEmpty(proyecto) && !string.IsNullOrEmpty(bucket))
{
    builder.Services.AddSingleton<IRepositorio>(new RepositorioFirestore(proyecto));
    builder.Services.AddSingleton<IAlmacen>(new AlmacenCloudStorage(bucket));
}
else
{
    builder.Services.AddSingleton<IRepositorio, RepositorioMemoria>();
    builder.Services.AddSingleton<IAlmacen>(new AlmacenLocal(Path.Combine(Path.GetTempPath(), "reportes-fotos")));
}
builder.Services.Configure<Microsoft.AspNetCore.Http.Features.FormOptions>(o => o.MultipartBodyLengthLimit = 40_000_000);

builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen(o =>
{
    o.SwaggerDoc("v1", new() { Title = "API de reporte de accidentes", Version = "v1" });
    o.OperationFilter<FormularioReporteFilter>();
    // Botón "Authorize" de Swagger: permite escribir la llave que se envía en X-Api-Key.
    o.AddSecurityDefinition("ApiKey", new Microsoft.OpenApi.Models.OpenApiSecurityScheme
    {
        Type = Microsoft.OpenApi.Models.SecuritySchemeType.ApiKey,
        In = Microsoft.OpenApi.Models.ParameterLocation.Header,
        Name = "X-Api-Key",
        Description = "Llave de la API (cabecera X-Api-Key)."
    });
    o.AddSecurityRequirement(new Microsoft.OpenApi.Models.OpenApiSecurityRequirement
    {
        [new Microsoft.OpenApi.Models.OpenApiSecurityScheme
        {
            Reference = new Microsoft.OpenApi.Models.OpenApiReference
                { Type = Microsoft.OpenApi.Models.ReferenceType.SecurityScheme, Id = "ApiKey" }
        }] = Array.Empty<string>()
    });
});

var app = builder.Build();

// Swagger UI en la raíz (/) para ver y probar el CRUD.
app.UseSwagger();
app.UseSwaggerUI(o => { o.SwaggerEndpoint("/swagger/v1/swagger.json", "Reportes v1"); o.RoutePrefix = ""; });

// Cloud Run indica el puerto en la variable PORT.
var port = Environment.GetEnvironmentVariable("PORT");
if (port is not null) app.Urls.Add($"http://0.0.0.0:{port}");

app.MapGet("/health", () => Results.Ok(new { estado = "ok", modo = proyecto is null ? "local" : "nube" }));

// Autenticación simple por llave: cabecera X-Api-Key (si API_KEY está definida).
app.Use(async (ctx, next) =>
{
    if (apiKey is not null && ctx.Request.Path.StartsWithSegments("/api") &&
        ctx.Request.Headers["X-Api-Key"] != apiKey)
    {
        ctx.Response.StatusCode = 401;
        await ctx.Response.WriteAsJsonAsync(new { error = "API key inválida." });
        return;
    }
    await next();
});

var api = app.MapGroup("/api/reportes");
var tiposValidos = new[] { "choque", "atropello", "volcamiento", "otro" };
string[] tiposImagen = { "image/jpeg", "image/png" };

ReporteVista Vista(Reporte r) => new(r.Id, r.Reportante, r.Documento, r.Telefono, r.Tipo, r.Lugar,
    r.Descripcion, r.Heridos, r.FechaAccidente,
    r.Fotos.Select((o, i) => string.IsNullOrEmpty(o) ? null : $"/api/reportes/{r.Id}/fotos/{i + 1}").ToList(),
    r.CreadoUtc, r.ActualizadoUtc);

static string? Validar(IFormCollection f)
{
    foreach (var c in new[] { "reportante", "documento", "telefono", "tipo", "lugar", "descripcion", "fechaAccidente" })
        if (string.IsNullOrWhiteSpace(f[c])) return $"El campo '{c}' es obligatorio.";
    if (!DateTime.TryParse(f["fechaAccidente"], out _)) return "fechaAccidente debe ser una fecha ISO 8601.";
    return null;
}

void Copiar(Reporte r, IFormCollection f)
{
    r.Reportante = f["reportante"]!; r.Documento = f["documento"]!; r.Telefono = f["telefono"]!;
    r.Tipo = f["tipo"].ToString().ToLowerInvariant(); r.Lugar = f["lugar"]!; r.Descripcion = f["descripcion"]!;
    r.Heridos = bool.TryParse(f["heridos"], out var h) && h; r.FechaAccidente = f["fechaAccidente"]!;
    r.ActualizadoUtc = DateTime.UtcNow.ToString("o");
}

async Task<string?> GuardarFotos(Reporte r, IFormFileCollection archivos, IAlmacen almacen)
{
    for (var i = 1; i <= 4; i++)
    {
        var a = archivos.GetFile($"foto{i}");
        if (a is null) continue;
        if (!tiposImagen.Contains(a.ContentType)) return $"foto{i}: solo JPEG o PNG.";
        if (a.Length is 0 or > 10_000_000) return $"foto{i}: tamaño inválido (máx. 10 MB).";
        var objeto = $"reportes/{r.Id}/foto{i}";
        await using var s = a.OpenReadStream();
        await almacen.GuardarAsync(objeto, s, a.ContentType);
        r.Fotos[i - 1] = objeto;
    }
    return null;
}

// CREATE: multipart/form-data. foto1 y foto2 obligatorias; foto3 y foto4 opcionales.
api.MapPost("/", async (HttpRequest req, IRepositorio repo, IAlmacen almacen) =>
{
    if (!req.HasFormContentType) return Results.BadRequest(new { error = "Se espera multipart/form-data." });
    var f = await req.ReadFormAsync();
    if (Validar(f) is { } e) return Results.BadRequest(new { error = e });
    if (!tiposValidos.Contains(f["tipo"].ToString().ToLowerInvariant()))
        return Results.BadRequest(new { error = $"tipo debe ser: {string.Join(", ", tiposValidos)}." });
    if (f.Files.GetFile("foto1") is null || f.Files.GetFile("foto2") is null)
        return Results.BadRequest(new { error = "foto1 y foto2 son obligatorias." });

    var r = new Reporte(); Copiar(r, f);
    if (await GuardarFotos(r, f.Files, almacen) is { } ef) return Results.BadRequest(new { error = ef });
    await repo.CrearAsync(r);
    return Results.Created($"/api/reportes/{r.Id}", Vista(r));
});

// READ (lista y detalle)
api.MapGet("/", async (IRepositorio repo) => (await repo.ListarAsync()).Select(Vista));
api.MapGet("/{id}", async (string id, IRepositorio repo) =>
    await repo.ObtenerAsync(id) is { } r ? Results.Ok(Vista(r)) : Results.NotFound());

api.MapGet("/{id}/fotos/{n:int}", async (string id, int n, IRepositorio repo, IAlmacen almacen) =>
{
    if (n is < 1 or > 4 || await repo.ObtenerAsync(id) is not { } r || string.IsNullOrEmpty(r.Fotos[n - 1]))
        return Results.NotFound();
    return await almacen.LeerAsync(r.Fotos[n - 1]) is { } x ? Results.Stream(x.Contenido, x.ContentType) : Results.NotFound();
});

// UPDATE: mismos campos; las fotos enviadas reemplazan a las anteriores, las omitidas se conservan.
api.MapPut("/{id}", async (string id, HttpRequest req, IRepositorio repo, IAlmacen almacen) =>
{
    if (await repo.ObtenerAsync(id) is not { } r) return Results.NotFound();
    if (!req.HasFormContentType) return Results.BadRequest(new { error = "Se espera multipart/form-data." });
    var f = await req.ReadFormAsync();
    if (Validar(f) is { } e) return Results.BadRequest(new { error = e });
    if (!tiposValidos.Contains(f["tipo"].ToString().ToLowerInvariant()))
        return Results.BadRequest(new { error = $"tipo debe ser: {string.Join(", ", tiposValidos)}." });
    Copiar(r, f);
    if (await GuardarFotos(r, f.Files, almacen) is { } ef) return Results.BadRequest(new { error = ef });
    await repo.ActualizarAsync(r);
    return Results.Ok(Vista(r));
});

// DELETE: borra el documento y sus fotos, pero solo si el reporte tiene al menos
// DIAS_MIN_ELIMINAR días desde su creación (30 por defecto).
var diasMinEliminar = int.TryParse(Environment.GetEnvironmentVariable("DIAS_MIN_ELIMINAR"), out var dm) ? dm : 30;
api.MapDelete("/{id}", async (string id, IRepositorio repo, IAlmacen almacen) =>
{
    if (await repo.ObtenerAsync(id) is not { } r) return Results.NotFound();
    var creado = DateTime.Parse(r.CreadoUtc, null, System.Globalization.DateTimeStyles.RoundtripKind).ToUniversalTime();
    var dias = (int)(DateTime.UtcNow - creado).TotalDays;
    if (dias < diasMinEliminar)
        return Results.Json(new { error = $"Solo se puede eliminar después de {diasMinEliminar} días de creado; faltan {diasMinEliminar - dias}." },
            statusCode: StatusCodes.Status409Conflict);
    foreach (var o in r.Fotos.Where(o => !string.IsNullOrEmpty(o))) await almacen.EliminarAsync(o);
    await repo.EliminarAsync(id);
    return Results.NoContent();
});

app.Run();
