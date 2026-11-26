import { CanActivate, Controller, ExecutionContext } from '@nestjs/common';

export class Auth<caret>Guard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}

@Controller()
export class UsersController {}
