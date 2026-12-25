// The caller supplies a UTF-8 decoded stream. Yielding one frame at a time
// keeps any following events in the generator until the next assertion.
export async function* events(stream) {
  let buffer = '';
  for await (const chunk of stream) {
    buffer += chunk;
    let boundary;
    while ((boundary = /\r?\n\r?\n/.exec(buffer))) {
      const frame = buffer.slice(0, boundary.index);
      buffer = buffer.slice(boundary.index + boundary[0].length);
      let name = 'message';
      const data = [];
      for (const line of frame.split(/\r?\n/)) {
        if (line.startsWith('event:')) name = line.slice(6).trim();
        if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''));
      }
      if (data.length) yield {name, data: JSON.parse(data.join('\n'))};
    }
  }
}
