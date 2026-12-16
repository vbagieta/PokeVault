import { render } from 'preact';
import { registerSW } from 'virtual:pwa-register';
import './styles/app.css';
import { App } from './App';

registerSW({ immediate: true });

render(<App />, document.getElementById('app')!);
