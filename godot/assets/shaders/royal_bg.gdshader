shader_type canvas_item;

// Smooth bandless royal background: radial gradient + rotating sunburst
// rays + faint diamond filigree. Colours are driven per-theme from GDScript.

uniform vec4 center_color : source_color = vec4(0.118, 0.294, 0.616, 1.0);
uniform vec4 edge_color : source_color = vec4(0.035, 0.094, 0.227, 1.0);
uniform vec4 accent_color : source_color = vec4(0.961, 0.769, 0.263, 1.0);

void fragment() {
	vec2 uv = UV;
	vec2 p = uv - vec2(0.5, 0.30);
	p.x *= 0.5625; // 720x1280 aspect correction
	float dist = length(p);

	// Radial gradient, smooth (no banding).
	float t = smoothstep(0.0, 0.85, dist);
	vec3 col = mix(center_color.rgb, edge_color.rgb, t);

	// Soft top glow.
	col += accent_color.rgb * 0.10 * exp(-dist * dist * 9.0);

	// Subtle rotating sunburst rays from the emblem area.
	float ang = atan(p.y, p.x);
	float rays = pow(0.5 + 0.5 * sin(ang * 18.0 + TIME * 0.05), 3.0);
	col += accent_color.rgb * rays * 0.045 * exp(-dist * 2.2);

	// Faint diamond filigree lattice.
	vec2 g = vec2(uv.x * 10.0, uv.y * 17.78);
	vec2 d = abs(fract(vec2(g.x + g.y, g.x - g.y)) - 0.5);
	float lattice = smoothstep(0.48, 0.5, max(d.x, d.y));
	col += vec3(1.0) * lattice * 0.035;

	// Gentle vignette at the very edges.
	col *= 1.0 - 0.25 * smoothstep(0.55, 1.05, dist);

	COLOR = vec4(col, 1.0);
}
