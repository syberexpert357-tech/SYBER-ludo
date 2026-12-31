shader_type canvas_item;

// Smooth bandless royal backdrop with warm central spotlight,
// slow sunburst rays, diamond filigree lattice, and soft edge vignette.

uniform vec4 center_color : source_color = vec4(0.118, 0.294, 0.620, 1.0);
uniform vec4 edge_color : source_color = vec4(0.035, 0.094, 0.227, 1.0);
uniform vec4 accent_color : source_color = vec4(0.961, 0.769, 0.263, 1.0);

void fragment() {
	vec2 uv = UV;
	vec2 p = uv - vec2(0.5, 0.34);
	p.x *= 0.5625;
	float dist = length(p);

	float t = smoothstep(0.0, 0.88, dist);
	vec3 col = mix(center_color.rgb, edge_color.rgb, t);

	// Warm central radial spotlight.
	col += accent_color.rgb * 0.11 * exp(-dist * dist * 7.5);

	// Gentle rotating sunburst rays.
	float ang = atan(p.y, p.x);
	float rays = pow(0.5 + 0.5 * sin(ang * 16.0 + TIME * 0.08), 3.0);
	col += accent_color.rgb * rays * 0.048 * exp(-dist * 2.0);

	// Subtle diamond filigree pattern.
	vec2 g = vec2(uv.x * 9.0, uv.y * 16.0);
	vec2 d = abs(fract(vec2(g.x + g.y, g.x - g.y)) - 0.5);
	float lattice = smoothstep(0.478, 0.5, max(d.x, d.y));
	col += accent_color.rgb * lattice * 0.045;

	// Edge vignette.
	col *= 1.0 - 0.28 * smoothstep(0.52, 1.04, dist);

	COLOR = vec4(col, 1.0);
}
