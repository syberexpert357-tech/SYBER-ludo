shader_type canvas_item;

// Smooth glossy 3D button/card overlay shader: curved top specular sheen
// and subtle diagonal shine sweep, used over StyleBoxFlat 3D bevels.

uniform float sheen_strength : hint_range(0.0, 1.0) = 0.28;
uniform float sweep_speed : hint_range(0.0, 2.0) = 0.22;

void fragment() {
	vec2 uv = UV;
	// Curved top specular dome.
	float arc = 0.42 - 0.14 * pow(uv.x * 2.0 - 1.0, 2.0);
	float top_gloss = smoothstep(arc + 0.04, arc - 0.04, uv.y) * smoothstep(0.0, 0.08, uv.y);
	float edge_fade = smoothstep(0.0, 0.08, uv.x) * smoothstep(1.0, 0.92, uv.x);
	float sheen = top_gloss * edge_fade * sheen_strength;

	// Subtle periodic diagonal glint.
	float phase = fract(TIME * sweep_speed);
	float glint = 0.0;
	if (phase < 0.28) {
		float sx = mix(-0.4, 1.4, phase / 0.28);
		float d = abs((uv.x + uv.y * 0.35) - sx);
		glint = smoothstep(0.14, 0.0, d) * 0.14;
	}

	// Bottom rim bounce light.
	float bottom = smoothstep(0.84, 0.98, uv.y) * 0.09 * edge_fade;

	vec3 c = vec3(1.0);
	float a = clamp(sheen + glint + bottom, 0.0, 0.55);
	COLOR = vec4(c, a);
}
